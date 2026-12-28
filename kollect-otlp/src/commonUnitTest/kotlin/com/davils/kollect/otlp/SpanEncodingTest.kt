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

package com.davils.kollect.otlp

import com.davils.kollect.core.Payload
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.SpanRecord
import com.davils.kollect.core.trace.spanRecorder
import com.davils.kollect.otlp.export.spanExportLimits
import com.davils.kollect.otlp.fixture.DecodedMessage
import com.davils.kollect.otlp.fixture.PARENT
import com.davils.kollect.otlp.fixture.SPAN
import com.davils.kollect.otlp.fixture.TRACE
import com.davils.kollect.otlp.fixture.contextOf
import com.davils.kollect.otlp.fixture.decoded
import com.davils.kollect.otlp.fixture.richSpan
import com.davils.kollect.otlp.fixture.spanOf
import com.davils.kollect.otlp.internal.OtlpFields
import com.davils.kollect.otlp.internal.SpanFields
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain

private const val START: Long = 1_700_000_000_000_000_001L
private const val LOCAL_PARENT: Long = 0x101L
private const val REMOTE_PARENT: Long = 0x301L
private const val EVENT_DROPS: Long = 3L
private const val LARGE: Int = 256
private const val RESOURCE_ATTRIBUTES: Int = 25
private const val TOO_LARGE: Int = 768
private const val SPANS: Int = 100
private const val WORK: String = "work"
private const val SECRET: String = "hunter2"
private const val GOLDEN: String =
    "0a100af7651916cd43dd8448eb211c80319c120800f067aa0ba902b72208b7ad6b71692033312a13" +
        "6b6f727465782e7365727665722e726f75746530023901002a36fe9c97174103002a36fe9c97174a" +
        "1c0a13687474702e726571756573742e6d6574686f6412050a034745544a0b0a05656d7074791202" +
        "0a004a160a0474657874120e0a0c4772c3b6c39f6520f09f9a8050015a220902002a36fe9c971712" +
        "0572657472791a0e0a07617474656d707412030a0132200360017a021802850101030000"

private val shop: Resource = resource("shop") { attribute(key = "service.version", value = "1.2.3") }

private fun Payload.resourceSpans(): DecodedMessage = decoded().message(SpanFields.REQUEST_RESOURCE_SPANS)

private fun Payload.scopeSpans(): DecodedMessage = resourceSpans().message(SpanFields.RESOURCE_SPANS_SCOPE_SPANS)

private fun Payload.spans(): List<DecodedMessage> = scopeSpans().messages(SpanFields.SCOPE_SPANS_SPANS)

private fun DecodedMessage.attributes(field: Int): List<Pair<String, String>> = messages(field).map { entry ->
    val value = entry.message(OtlpFields.KEY_VALUE_VALUE)
    entry.texts(OtlpFields.KEY_VALUE_KEY).single() to value.texts(OtlpFields.ANY_STRING).single()
}

private fun DecodedMessage.statusCode(): Long {
    val status = message(SpanFields.STATUS)
    return status.varints(SpanFields.STATUS_CODE).single()
}

private fun encoded(span: SpanRecord): DecodedMessage {
    val batch = encodeOtlp(listOf(span), shop)
    val spans = batch.payloads.single().spans()
    return spans.single()
}

class SpanEncodingTest : FunSpec({
    test("a request carries the resource, the scope and the spans") {
        val batch = encodeOtlp(listOf(spanOf(), richSpan()), shop)
        val payload = batch.payloads.single()
        payload.contentType shouldBe "application/x-protobuf"
        payload.decoded().numbers shouldBe setOf(SpanFields.REQUEST_RESOURCE_SPANS)
        val resource = payload.resourceSpans().message(SpanFields.RESOURCE_SPANS_RESOURCE)
        resource.attributes(OtlpFields.RESOURCE_ATTRIBUTES) shouldContainExactly shop.attributes
        val scope = payload.scopeSpans().message(SpanFields.SCOPE_SPANS_SCOPE)
        scope.texts(OtlpFields.SCOPE_NAME) shouldContainExactly listOf("kollect")
        payload.spans() shouldHaveSize 2
        batch.toString() shouldBe "OtlpSpanBatch(1 requests, 2 spans, 0 dropped)"
    }

    test("a span is written byte for byte as protoc reads it with trace.proto of OTLP 1.12.0") {
        encoded(richSpan()).text shouldBe GOLDEN
    }

    test("a span carries its identity, times and counts") {
        val span = encoded(richSpan())
        span.hex(SpanFields.TRACE_ID) shouldContainExactly listOf(TRACE)
        span.hex(SpanFields.SPAN_ID) shouldContainExactly listOf(SPAN)
        span.hex(SpanFields.PARENT_SPAN_ID) shouldContainExactly listOf(PARENT)
        span.texts(SpanFields.NAME) shouldContainExactly listOf(richSpan().operation)
        span.fixed64(SpanFields.START) shouldContainExactly listOf(START)
        span.fixed64(SpanFields.END) shouldContainExactly listOf(START + 2L)
        span.attributes(SpanFields.ATTRIBUTES) shouldContainExactly richSpan().attributes
        span.varints(SpanFields.DROPPED_ATTRIBUTES) shouldContainExactly listOf(1L)
        span.varints(SpanFields.DROPPED_EVENTS) shouldContainExactly listOf(1L)
        val event = span.message(SpanFields.EVENTS)
        event.fixed64(SpanFields.EVENT_TIME) shouldContainExactly listOf(START + 1L)
        event.texts(SpanFields.EVENT_NAME) shouldContainExactly listOf("retry")
        event.attributes(SpanFields.EVENT_ATTRIBUTES) shouldContainExactly listOf("attempt" to "2")
        event.varints(SpanFields.EVENT_DROPPED_ATTRIBUTES) shouldContainExactly listOf(EVENT_DROPS)
    }

    test("a root has no parent, and an attribute without text is still a string") {
        val root = encoded(spanOf(attributes = listOf("empty" to "")))
        (SpanFields.PARENT_SPAN_ID in root.numbers) shouldBe false
        root.attributes(SpanFields.ATTRIBUTES) shouldContainExactly listOf("empty" to "")
        root.fixed32(SpanFields.FLAGS) shouldContainExactly listOf(LOCAL_PARENT)
    }

    test("the parent of this process is marked as local and the one of another as remote") {
        val local = encoded(spanOf(parent = contextOf(PARENT)))
        local.fixed32(SpanFields.FLAGS) shouldContainExactly listOf(LOCAL_PARENT)
        val remote = encoded(spanOf(parent = contextOf(PARENT, isRemote = true)))
        remote.fixed32(SpanFields.FLAGS) shouldContainExactly listOf(REMOTE_PARENT)
    }

    test("every kind and outcome has the number of the specification") {
        val kinds = SpanKind.entries.map { kind -> encoded(spanOf(kind = kind)) }
        val numbers = kinds.flatMap { span -> span.varints(SpanFields.KIND) }
        numbers shouldContainExactly (1L..SpanKind.entries.size).toList()
        encoded(spanOf(outcome = SpanOutcome.Ok)).statusCode() shouldBe 1L
        encoded(spanOf(outcome = SpanOutcome.Error)).statusCode() shouldBe 2L
    }

    test("no spans make no request") {
        val batch = encodeOtlp(emptyList(), shop)
        batch.payloads.shouldBeEmpty()
        batch.spans shouldBe 0
    }

    test("requests hold as many spans as the limit and no more") {
        val limits = spanExportLimits { maximumSpansPerPayload = 2 }
        encodeOtlp(List(2) { spanOf() }, shop, limits).payloads shouldHaveSize 1
        val operations = listOf("a", "b", "c")
        val batch = encodeOtlp(operations.map { operation -> spanOf(operation) }, shop, limits)
        batch.spansPerPayload shouldContainExactly listOf(2, 1)
        val spans = batch.payloads.flatMap { payload -> payload.spans() }
        spans.flatMap { span -> span.texts(SpanFields.NAME) } shouldContainExactly operations
    }

    test("requests stay within their bytes, a large resource included") {
        val large = resource("shop") {
            repeat(RESOURCE_ATTRIBUTES) { index ->
                allow("cloud.k$index")
                attribute(key = "cloud.k$index", value = "x".repeat(LARGE))
            }
        }
        val envelope = encodeOtlp(listOf(spanOf()), large).payloads.single()
        val limits = spanExportLimits { maximumPayloadBytes = envelope.size + LARGE }
        val batch = encodeOtlp(List(SPANS) { richSpan() }, large, limits)
        batch.spans shouldBe SPANS
        batch.payloads.forEach { payload -> payload.size shouldBeLessThanOrEqual limits.maximumPayloadBytes }
        batch.payloads.sumOf { payload -> payload.spans().size } shouldBe SPANS
    }

    test("a span that never fits is left out and counted, and the others are kept") {
        val limits = spanExportLimits { maximumPayloadBytes = TOO_LARGE }
        val huge = spanOf(attributes = listOf("text" to "x".repeat(TOO_LARGE)))
        val batch = encodeOtlp(listOf(spanOf(), huge, spanOf()), shop, limits)
        batch.spans shouldBe 2
        batch.droppedSpans shouldBe 1
        encodeOtlp(listOf(spanOf()), shop, spanExportLimits { maximumPayloadBytes = 1 }).droppedSpans shouldBe 1
    }

    test("a secret given to a recorder never reaches a request") {
        val spans = mutableListOf<SpanRecord>()
        val recorder = spanRecorder(sink = { span -> spans.add(span) })
        val span = recorder.start(WORK)
        span.attribute(key = "user.password", value = SECRET)
        span.event("sent", mapOf("access_token" to SECRET))
        span.end(SpanOutcome.Ok)
        val request = encodeOtlp(spans, shop).payloads.single()
        request.copyBytes().decodeToString() shouldNotContain SECRET
        val written = request.spans().single()
        written.attributes(SpanFields.ATTRIBUTES) shouldContainExactly listOf("user.password" to "****")
    }
})
