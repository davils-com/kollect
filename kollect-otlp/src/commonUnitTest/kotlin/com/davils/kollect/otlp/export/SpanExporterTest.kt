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

package com.davils.kollect.otlp.export

import com.davils.kollect.core.Payload
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.spanRecorder
import com.davils.kollect.otlp.fixture.DecodedMessage
import com.davils.kollect.otlp.fixture.GatedTransport
import com.davils.kollect.otlp.fixture.PARENT
import com.davils.kollect.otlp.fixture.ScriptedTransport
import com.davils.kollect.otlp.fixture.TRACE
import com.davils.kollect.otlp.fixture.contextOf
import com.davils.kollect.otlp.fixture.decoded
import com.davils.kollect.otlp.fixture.spanOf
import com.davils.kollect.otlp.internal.SpanFields
import com.davils.kollect.otlp.resource
import com.davils.konfetti.core.bus.Entropy
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val QUEUED: Int = 4
private const val BATCH: Int = 2
private const val FLOOD: Int = 10_000
private const val SMALL: Int = 1_024
private const val HALF_OF_SMALL: Int = 256
private const val ATTEMPTS: Int = 3

private val INTERVAL: Duration = 5.seconds
private val LONG: Duration = 1.hours
private val SHORT: Duration = 1.milliseconds

private fun ExportAccounting.isBalanced(): Boolean = produced == delivered + rejected + dropped.values.sum() + pending

private fun CoroutineScope.exporterOf(
    transport: Transport,
    configure: SpanExporterBuilder.() -> Unit = {},
): SpanExporter = spanExporter(
    scope = this,
    resource = resource("shop"),
    transport = transport,
    configure = configure,
)

private fun SpanExporterBuilder.tightly() {
    interval = LONG
    limits = spanExportLimits {
        maximumQueuedSpans = QUEUED
        maximumSpansPerPayload = BATCH
        maximumAttempts = 2
    }
}

private fun SpanExporter.acceptAll(count: Int) {
    repeat(count) { index -> accept(spanOf(operation = "work$index")) }
}

private fun Payload.spans(): List<DecodedMessage> {
    val resourceSpans = decoded().message(SpanFields.REQUEST_RESOURCE_SPANS)
    val scopeSpans = resourceSpans.message(SpanFields.RESOURCE_SPANS_SCOPE_SPANS)
    return scopeSpans.messages(SpanFields.SCOPE_SPANS_SPANS)
}

private suspend fun withScope(block: suspend CoroutineScope.() -> Unit) {
    val scope = CoroutineScope(currentCoroutineContext() + Job())
    try {
        scope.block()
    } finally {
        scope.cancel()
    }
}

class SpanExporterTest : FunSpec({
    coroutineTestScope = true

    context("a batch") {
        test("is sent after the interval") {
            withScope {
                val transport = ScriptedTransport(listOf(Delivery.Accepted()))
                val exporter = exporterOf(transport)
                exporter.acceptAll(QUEUED)
                exporter.accounting().pending shouldBe QUEUED.toLong()
                delay(INTERVAL - SHORT)
                transport.sent.shouldBeEmpty()
                delay(SHORT * 2)
                transport.sent shouldHaveSize 1
                val accounting = exporter.accounting()
                accounting.delivered shouldBe QUEUED.toLong()
                accounting.pending shouldBe 0L
                exporter.toString() shouldContain "delivered=$QUEUED"
                delay(INTERVAL * 2)
                transport.sent shouldHaveSize 1
            }
        }

        test("is sent at once when it is full") {
            withScope {
                val transport = ScriptedTransport(listOf(Delivery.Accepted()))
                val exporter = exporterOf(transport) { tightly() }
                delay(SHORT)
                exporter.acceptAll(BATCH - 1)
                delay(SHORT)
                transport.sent.shouldBeEmpty()
                exporter.acceptAll(1)
                delay(SHORT)
                transport.sent shouldHaveSize 1
            }
        }

        test("holds what waited and leaves later spans to the next one") {
            withScope {
                val transport = GatedTransport()
                val exporter = exporterOf(transport) { interval = INTERVAL }
                exporter.acceptAll(1)
                delay(INTERVAL + SHORT)
                exporter.acceptAll(1)
                transport.open()
                delay(SHORT)
                transport.sent shouldHaveSize 1
                delay(INTERVAL)
                transport.sent shouldHaveSize 2
            }
        }
    }

    context("a receiver that does not answer") {
        test("costs spans, never memory or time") {
            withScope {
                val transport = GatedTransport()
                val events = mutableListOf<ExportEvent>()
                val exporter = exporterOf(transport) {
                    tightly()
                    observer = ExportObserver { event -> events.add(event) }
                }
                exporter.acceptAll(QUEUED)
                exporter.accounting().dropped shouldBe emptyMap()
                exporter.acceptAll(1)
                exporter.accounting().dropped shouldBe mapOf(DropReason.QueueFull to 1L)
                delay(LONG)
                exporter.acceptAll(FLOOD)
                val stuck = exporter.accounting()
                stuck.pending shouldBe QUEUED.toLong()
                stuck.dropped shouldBe mapOf(DropReason.QueueFull to FLOOD + 1L)
                stuck.isBalanced() shouldBe true
                transport.sent shouldHaveSize 1
                transport.open()
                exporter.flush(LONG).delivered shouldBe QUEUED.toLong()
                events.filterIsInstance<ExportEvent.Dropped>().map(ExportEvent.Dropped::points) shouldContainExactly
                    listOf(1L, FLOOD.toLong())
                exporter.acceptAll(QUEUED)
                exporter.flush(LONG).delivered shouldBe QUEUED * 2L
            }
        }

        test("is bounded by the bytes of the waiting spans as well") {
            withScope {
                val exporter = exporterOf(GatedTransport()) {
                    interval = LONG
                    limits = spanExportLimits { maximumQueuedBytes = SMALL }
                }
                exporter.accept(spanOf(operation = "x".repeat(HALF_OF_SMALL)))
                exporter.accept(spanOf(operation = ""))
                exporter.accounting().dropped shouldBe mapOf(DropReason.QueueFull to 1L)
                exporter.accounting().pending shouldBe 1L
            }
        }

        test("loses a request after its last attempt and goes on with the next") {
            withScope {
                val answers = listOf(Delivery.Retryable, Delivery.Throttled(1.seconds), Delivery.Accepted())
                val transport = ScriptedTransport(answers)
                val exporter = exporterOf(transport) { tightly() }
                exporter.acceptAll(QUEUED)
                val accounting = exporter.flush(LONG)
                accounting.dropped shouldBe mapOf(DropReason.RetriesExhausted to 2L)
                accounting.delivered shouldBe 2L
                accounting.isBalanced() shouldBe true
                transport.sent shouldHaveSize ATTEMPTS
            }
        }

        test("keeps the spans of a flush that timed out for the next one") {
            withScope {
                val exporter = exporterOf(ScriptedTransport(listOf(null, Delivery.Accepted()))) { interval = LONG }
                exporter.acceptAll(2)
                exporter.flush(1.seconds).pending shouldBe 2L
                exporter.flush(LONG).delivered shouldBe 2L
            }
        }
    }

    test("counts what a receiver rejects, in full or in part") {
        withScope {
            val answers = listOf(Delivery.Accepted(rejectedPoints = 1L), Delivery.Rejected)
            val exporter = exporterOf(ScriptedTransport(answers)) { tightly() }
            exporter.acceptAll(QUEUED)
            val accounting = exporter.flush(LONG)
            accounting.delivered shouldBe 1L
            accounting.rejected shouldBe 1L
            accounting.dropped shouldBe mapOf(DropReason.Rejected to 2L)
            accounting.isBalanced() shouldBe true
        }
    }

    test("drops spans that never fit into a request and sends the others") {
        withScope {
            val transport = ScriptedTransport(listOf(Delivery.Accepted()))
            val exporter = exporterOf(transport) {
                interval = LONG
                limits = spanExportLimits {
                    maximumPayloadBytes = SMALL
                    maximumSpansPerPayload = 1
                }
            }
            exporter.accept(spanOf(operation = "x".repeat(SMALL)))
            exporter.accept(spanOf())
            val accounting = exporter.flush(LONG)
            accounting.dropped shouldBe mapOf(DropReason.TooLarge to 1L)
            accounting.delivered shouldBe 1L
            accounting.isBalanced() shouldBe true
        }
    }

    context("a shutdown") {
        test("sends what waits and takes nothing afterwards") {
            withScope {
                val transport = ScriptedTransport(listOf(Delivery.Accepted()))
                val exporter = exporterOf(transport)
                exporter.acceptAll(QUEUED)
                exporter.shutdown(LONG).delivered shouldBe QUEUED.toLong()
                exporter.acceptAll(1)
                val accounting = exporter.shutdown(LONG)
                accounting.dropped shouldBe mapOf(DropReason.ShutdownDeadline to 1L)
                accounting.isBalanced() shouldBe true
                transport.sent shouldHaveSize 1
            }
        }

        test("ends at its deadline and drops the rest, a request under way included") {
            withScope {
                val exporter = exporterOf(GatedTransport()) { tightly() }
                exporter.acceptAll(QUEUED + 1)
                val accounting = exporter.shutdown(1.seconds)
                accounting.dropped shouldBe
                    mapOf(DropReason.QueueFull to 1L, DropReason.ShutdownDeadline to QUEUED.toLong())
                accounting.pending shouldBe 0L
                accounting.isBalanced() shouldBe true
            }
        }
    }

    test("a cancelled scope stops the exporter, and its queue stays bounded") {
        val scope = CoroutineScope(currentCoroutineContext() + Job())
        val transport = ScriptedTransport(listOf(Delivery.Accepted()))
        val exporter = scope.exporterOf(transport) { tightly() }
        scope.cancel()
        exporter.acceptAll(FLOOD)
        delay(LONG * 2)
        transport.sent.shouldBeEmpty()
        val accounting = exporter.accounting()
        accounting.pending shouldBe QUEUED.toLong()
        accounting.isBalanced() shouldBe true
    }

    test("a failing transport, entropy or observer never reaches the traced work") {
        withScope {
            val exporter = exporterOf(transport = { throw CancellationException("foreign") }) {
                tightly()
                entropy = Entropy { error("broken") }
                observer = ExportObserver { error("broken") }
            }
            val recorder = spanRecorder(exporter)
            recorder.start("work").end(SpanOutcome.Ok)
            exporter.flush(LONG).dropped shouldBe mapOf(DropReason.RetriesExhausted to 1L)
            recorder.failures shouldBe 0L
        }
    }

    test("a call through two services is one trace") {
        withScope {
            val transport = ScriptedTransport(listOf(Delivery.Accepted()))
            val exporter = exporterOf(transport)
            val recorder = spanRecorder(exporter)
            val server = recorder.start("server", SpanKind.Server, contextOf(PARENT, isRemote = true))
            val client = recorder.start("client", SpanKind.Client, server.context)
            client.end(SpanOutcome.Ok)
            server.end(SpanOutcome.Ok)
            exporter.flush(LONG)
            val [sentClient, sentServer] = transport.sent.single().spans()
            sentClient.hex(SpanFields.TRACE_ID) shouldContainExactly listOf(TRACE)
            sentServer.hex(SpanFields.TRACE_ID) shouldContainExactly listOf(TRACE)
            sentClient.hex(SpanFields.PARENT_SPAN_ID) shouldContainExactly sentServer.hex(SpanFields.SPAN_ID)
            sentServer.hex(SpanFields.PARENT_SPAN_ID) shouldContainExactly listOf(PARENT)
        }
    }
})
