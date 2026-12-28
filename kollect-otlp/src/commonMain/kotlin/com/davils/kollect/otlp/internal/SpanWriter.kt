/*
 * Copyright 2026 Davils
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

@file:OptIn(DavilsInternal::class)

package com.davils.kollect.otlp.internal

import com.davils.kollect.core.Payload
import com.davils.kollect.core.trace.SpanEvent
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.SpanRecord
import com.davils.kollect.otlp.OtlpSpanBatch
import com.davils.kollect.otlp.Resource
import com.davils.kollect.otlp.export.SpanExportLimits
import com.davils.kollect.otlp.internal.wire.ProtoWriter
import com.davils.kore.core.annotation.DavilsInternal
import kotlin.time.Instant

private const val NANOSECONDS_PER_SECOND: Long = 1_000_000_000L
private const val SCOPE_NAME: String = "kollect"
private const val MESSAGE_OVERHEAD: Int = 6
private const val ENVELOPE_MESSAGES: Int = 4

internal class SpanWriter(resource: Resource, private val limits: SpanExportLimits) {
    private val resourceBytes: ByteArray = resourceOf(resource)
    private val scopeBytes: ByteArray = scopeOf()
    private val budget: Int =
        limits.maximumPayloadBytes - resourceBytes.size - scopeBytes.size - ENVELOPE_MESSAGES * MESSAGE_OVERHEAD

    fun write(spans: List<SpanRecord>): OtlpSpanBatch {
        val encoded = spans.map(::spanOf)
        val fitting = encoded.filter { span -> sizeOf(span) <= budget }
        val requests = packed(fitting)
        return OtlpSpanBatch(
            payloads = requests.map(::payloadOf),
            spans = fitting.size,
            droppedSpans = encoded.size - fitting.size,
            spansPerPayload = requests.map { request -> request.size },
        )
    }

    private fun sizeOf(span: ByteArray): Int = span.size + MESSAGE_OVERHEAD

    private fun packed(spans: List<ByteArray>): List<List<ByteArray>> {
        val requests = mutableListOf<MutableList<ByteArray>>()
        var free = 0
        spans.forEach { span ->
            val size = sizeOf(span)
            val isFitting = size <= free && requests.last().size < limits.maximumSpansPerPayload
            if (!isFitting) {
                requests.add(mutableListOf())
                free = budget
            }
            requests.last().add(span)
            free -= size
        }
        return requests
    }

    private fun payloadOf(spans: List<ByteArray>): Payload {
        val scopeSpans = ProtoWriter()
        scopeSpans.bytes(SpanFields.SCOPE_SPANS_SCOPE, scopeBytes)
        spans.forEach { span -> scopeSpans.bytes(SpanFields.SCOPE_SPANS_SPANS, span) }
        val request = ProtoWriter()
        request.message(SpanFields.REQUEST_RESOURCE_SPANS) {
            bytes(SpanFields.RESOURCE_SPANS_RESOURCE, resourceBytes)
            bytes(SpanFields.RESOURCE_SPANS_SCOPE_SPANS, scopeSpans.toByteArray())
        }
        return Payload(request.toByteArray(), OtlpFields.CONTENT_TYPE)
    }

    private fun resourceOf(resource: Resource): ByteArray {
        val writer = ProtoWriter()
        writer.attributes(OtlpFields.RESOURCE_ATTRIBUTES, resource.attributes)
        return writer.toByteArray()
    }

    private fun scopeOf(): ByteArray {
        val writer = ProtoWriter()
        writer.string(OtlpFields.SCOPE_NAME, SCOPE_NAME)
        return writer.toByteArray()
    }

    private fun spanOf(span: SpanRecord): ByteArray {
        val writer = ProtoWriter()
        writer.identity(span)
        writer.string(SpanFields.NAME, span.operation)
        writer.uint64(SpanFields.KIND, kindOf(span.kind))
        writer.fixed64(SpanFields.START, nanosOf(span.start))
        writer.fixed64(SpanFields.END, nanosOf(span.end))
        writer.attributes(SpanFields.ATTRIBUTES, span.attributes)
        writer.uint64(SpanFields.DROPPED_ATTRIBUTES, span.droppedAttributes.toLong())
        span.events.forEach { event -> writer.message(SpanFields.EVENTS) { event(event) } }
        writer.uint64(SpanFields.DROPPED_EVENTS, span.droppedEvents.toLong())
        writer.message(SpanFields.STATUS) { uint64(SpanFields.STATUS_CODE, statusOf(span.outcome)) }
        writer.fixed32(field = SpanFields.FLAGS, value = flagsOf(span))
        return writer.toByteArray()
    }

    private fun ProtoWriter.identity(span: SpanRecord) {
        val context = span.context
        bytes(SpanFields.TRACE_ID, context.traceId.value.hexToByteArray())
        bytes(SpanFields.SPAN_ID, context.spanId.value.hexToByteArray())
        span.parent?.let { parent -> bytes(SpanFields.PARENT_SPAN_ID, parent.spanId.value.hexToByteArray()) }
    }

    private fun ProtoWriter.event(event: SpanEvent) {
        fixed64(SpanFields.EVENT_TIME, nanosOf(event.time))
        string(SpanFields.EVENT_NAME, event.name)
        attributes(SpanFields.EVENT_ATTRIBUTES, event.attributes)
        uint64(SpanFields.EVENT_DROPPED_ATTRIBUTES, event.droppedAttributes.toLong())
    }

    private fun ProtoWriter.attributes(field: Int, attributes: List<Pair<String, String>>) {
        attributes.forEach { [key, value] ->
            message(field) {
                string(OtlpFields.KEY_VALUE_KEY, key)
                message(OtlpFields.KEY_VALUE_VALUE) { bytes(OtlpFields.ANY_STRING, value.encodeToByteArray()) }
            }
        }
    }

    private fun flagsOf(span: SpanRecord): Int {
        val sampled = SpanFields.FLAG_SAMPLED.takeIf { span.context.isSampled } ?: 0
        val remote = SpanFields.FLAG_REMOTE.takeIf { span.parent?.isRemote == true } ?: 0
        return sampled or SpanFields.FLAG_HAS_REMOTE or remote
    }

    private fun kindOf(kind: SpanKind): Long = when (kind) {
        SpanKind.Internal -> SpanFields.KIND_INTERNAL
        SpanKind.Server -> SpanFields.KIND_SERVER
        SpanKind.Client -> SpanFields.KIND_CLIENT
        SpanKind.Producer -> SpanFields.KIND_PRODUCER
        SpanKind.Consumer -> SpanFields.KIND_CONSUMER
    }

    private fun statusOf(outcome: SpanOutcome): Long = when (outcome) {
        SpanOutcome.Ok -> SpanFields.STATUS_OK
        SpanOutcome.Error -> SpanFields.STATUS_ERROR
    }

    private fun nanosOf(instant: Instant): Long =
        instant.epochSeconds * NANOSECONDS_PER_SECOND + instant.nanosecondsOfSecond
}
