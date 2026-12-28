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

package com.davils.kollect.core.trace

import com.davils.kollect.core.fixture.SPAN
import com.davils.kollect.core.fixture.recorderInto
import com.davils.kollect.core.fixture.remoteParent
import com.davils.kollect.core.fixture.testClock
import com.davils.kollect.core.limit.spanLimits
import com.davils.kore.core.random.Entropy
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val CHECKOUT: String = "checkout"
private const val LIMIT: Int = 3
private const val SPANS: Int = 1_000
private const val REDACTED: String = "****"
private const val METHOD: String = "http.request.method"
private const val NAME: String = "user.name"
private const val RETRY: String = "retry"
private const val BROKEN: String = "broken"

private val HOSTILE: List<String> = listOf("line\nbreak", "\u0000", "\u009B", "\uD800", "\uDC00x")

private fun recordOf(configure: SpanRecorderBuilder.() -> Unit = {}, block: (Span) -> Unit): SpanRecord {
    val spans = mutableListOf<SpanRecord>()
    val span = recorderInto(spans, configure = configure).start(CHECKOUT)
    block(span)
    span.end(SpanOutcome.Ok)
    return spans.single()
}

class SpanRecorderTest : FunSpec({
    context("a span") {
        test("is recorded with its identity, times, attributes, events and outcome") {
            val spans = mutableListOf<SpanRecord>()
            val clock = testClock()
            val started = clock.now()
            val recorder = recorderInto(spans, clock)
            val span = recorder.start(CHECKOUT, SpanKind.Server, remoteParent())
            span.attribute(key = METHOD, value = "GET")
            clock.advanceBy(1.seconds)
            span.event(RETRY, mapOf("attempt" to "2"))
            clock.advanceBy(1.milliseconds)
            spans.shouldBeEmpty()
            span.end(SpanOutcome.Error)
            val record = spans.single()
            record.context shouldBe span.context
            record.parent shouldBe remoteParent()
            record.operation shouldBe CHECKOUT
            record.kind shouldBe SpanKind.Server
            record.start shouldBe started
            record.end shouldBe started + 1.seconds + 1.milliseconds
            record.outcome shouldBe SpanOutcome.Error
            record.attributes shouldContainExactly listOf(METHOD to "GET")
            val event = record.events.single()
            event.name shouldBe RETRY
            event.time shouldBe started + 1.seconds
            event.attributes shouldContainExactly listOf("attempt" to "2")
            listOf(event.droppedAttributes, record.droppedAttributes, record.droppedEvents) shouldBe listOf(0, 0, 0)
        }

        test("belongs to the trace of its parent and has an id of its own") {
            val recorder = recorderInto(mutableListOf())
            val server = recorder.start(CHECKOUT, SpanKind.Server, remoteParent()).context.shouldNotBeNull()
            server.traceId shouldBe remoteParent().traceId
            server.spanId shouldNotBe SpanId.of(SPAN)
            server.isRemote shouldBe false
            val client = recorder.start("payment", SpanKind.Client, server).context.shouldNotBeNull()
            client.traceId shouldBe server.traceId
            client.spanId shouldNotBe server.spanId
        }

        test("without a parent begins a new trace") {
            val spans = mutableListOf<SpanRecord>()
            val recorder = recorderInto(spans)
            repeat(SPANS) { recorder.start(CHECKOUT).end(SpanOutcome.Ok) }
            spans.map { span -> span.context.traceId }.distinct() shouldHaveSize SPANS
            spans.map { span -> span.context.spanId }.distinct() shouldHaveSize SPANS
            spans.first().parent.shouldBeNull()
        }

        test("ends once and takes nothing afterwards") {
            val spans = mutableListOf<SpanRecord>()
            val span = recorderInto(spans).start(CHECKOUT)
            span.end(SpanOutcome.Ok)
            span.attribute(key = "late", value = "1")
            span.event("late")
            span.end(SpanOutcome.Error)
            val record = spans.single()
            record.outcome shouldBe SpanOutcome.Ok
            record.attributes.shouldBeEmpty()
            record.events.shouldBeEmpty()
            record.droppedAttributes shouldBe 0
        }

        test("that is not recorded takes everything and stores nothing") {
            val spans = mutableListOf<SpanRecord>()
            val span = recorderInto(spans).start(CHECKOUT, SpanKind.Server, remoteParent(isSampled = false))
            span.attribute(key = "a", value = "1")
            span.event(RETRY)
            span.end(SpanOutcome.Ok)
            spans.shouldBeEmpty()
            span.context.shouldNotBeNull().traceparent shouldContain "-00"
        }

        test("traced in a block is a child of the parent and fails with the block") {
            val spans = mutableListOf<SpanRecord>()
            val recorder = recorderInto(spans)
            recorder.traced(CHECKOUT, SpanKind.Client, remoteParent()) { span -> span.context } shouldNotBe null
            shouldThrow<IllegalStateException> { recorder.traced(CHECKOUT, SpanKind.Client, null) { error("failed") } }
            spans.map(SpanRecord::outcome) shouldContainExactly listOf(SpanOutcome.Ok, SpanOutcome.Error)
            spans.map(SpanRecord::parent) shouldContainExactly listOf(remoteParent(), null)
        }
    }

    context("the limits of a span") {
        test("hold at the limit and count what is one past it") {
            val record = recordOf({ limits = spanLimits { maximumAttributes = LIMIT } }) { span ->
                repeat(LIMIT + 2) { index -> span.attribute(key = "k$index", value = "v") }
                span.attribute(key = "k0", value = "replaced")
            }
            record.attributes shouldContainExactly listOf("k0" to "replaced", "k1" to "v", "k2" to "v")
            record.droppedAttributes shouldBe 2
        }

        test("bound the events and their attributes") {
            val bounded = spanLimits {
                maximumEvents = 2
                maximumAttributesPerEvent = 1
            }
            val record = recordOf({ limits = bounded }) { span ->
                span.event("first", mapOf("a" to "1"))
                span.event("second", mapOf("a" to "1", "b" to "2"))
                span.event("third")
            }
            record.events.map(SpanEvent::name) shouldContainExactly listOf("first", "second")
            record.events.map(SpanEvent::droppedAttributes) shouldContainExactly listOf(0, 1)
            record.droppedEvents shouldBe 1
        }

        test("leave out a value that is one character too long instead of cutting it") {
            val record = recordOf({ limits = spanLimits { maximumValueLength = LIMIT } }) { span ->
                span.attribute(key = "fits", value = "x".repeat(LIMIT))
                span.attribute(key = "long", value = "x".repeat(LIMIT + 1))
            }
            record.attributes shouldContainExactly listOf("fits" to "xxx")
            record.droppedAttributes shouldBe 1
        }

        test("bound the names of operations and events") {
            val spans = mutableListOf<SpanRecord>()
            val recorder = recorderInto(spans) { limits = spanLimits { maximumNameLength = LIMIT } }
            listOf("abc", "abcd", "").forEach { name ->
                val span = recorder.start(name)
                span.event(name)
                span.end(SpanOutcome.Ok)
            }
            spans.map(SpanRecord::operation) shouldContainExactly
                listOf("abc", SpanRecord.INVALID_OPERATION, SpanRecord.INVALID_OPERATION)
            spans.map(SpanRecord::droppedEvents) shouldContainExactly listOf(0, 1, 1)
        }
    }

    context("hostile input") {
        test("never reaches a record") {
            HOSTILE.forEach { text ->
                val spans = mutableListOf<SpanRecord>()
                val span = recorderInto(spans).start(text)
                span.attribute(key = "value", value = text)
                span.attribute(key = text, value = "key")
                span.event(text)
                span.event("event", mapOf(text to "key", "value" to text))
                span.end(SpanOutcome.Ok)
                val record = spans.single()
                record.operation shouldBe SpanRecord.INVALID_OPERATION
                record.attributes.shouldBeEmpty()
                record.droppedAttributes shouldBe 2
                record.droppedEvents shouldBe 1
                val event = record.events.single()
                event.attributes.shouldBeEmpty()
                event.droppedAttributes shouldBe 2
            }
        }

        test("in the key of an attribute that breaks the grammar is left out") {
            val record = recordOf { span ->
                listOf("", "Upper", "a..b", "a-b", "9a", "a".repeat(SPANS)).forEach { key ->
                    span.attribute(key = key, value = "v")
                }
            }
            record.attributes.shouldBeEmpty()
        }
    }

    context("sensitive attributes") {
        test("are redacted in spans and events before they are stored") {
            val record = recordOf { span ->
                span.attribute(key = "db.password", value = "hunter2")
                span.attribute(key = "http.request.header.authorization", value = "Bearer x\n")
                span.event("login", mapOf("session.id" to "s-1", "user.kind" to "guest"))
            }
            record.attributes.map { [_, value] -> value } shouldContainExactly listOf(REDACTED, REDACTED)
            record.events.single().attributes shouldContainExactly
                listOf("session.id" to REDACTED, "user.kind" to "guest")
            record.toString() shouldNotContain "hunter2"
        }

        test("follow the redaction of the recorder") {
            val open = recordOf({ redaction = AttributeRedaction.None }) { span ->
                span.attribute(key = "token.kind", value = "access")
            }
            open.attributes shouldContainExactly listOf("token.kind" to "access")
            val closed = recordOf({ redaction = AttributeRedaction { key -> key.value == NAME } }) { span ->
                span.attribute(key = NAME, value = "ada")
            }
            closed.attributes shouldContainExactly listOf(NAME to REDACTED)
        }
    }

    context("foreign code that fails") {
        test("records nothing when the sampler throws") {
            val spans = mutableListOf<SpanRecord>()
            val recorder = recorderInto(spans) { sampler = Sampler { _, _, _ -> error(BROKEN) } }
            val span = recorder.start(CHECKOUT)
            span.context.shouldNotBeNull().isSampled shouldBe false
            span.end(SpanOutcome.Ok)
            spans.shouldBeEmpty()
            recorder.failures shouldBe 1L
        }

        test("redacts when the redaction throws") {
            val spans = mutableListOf<SpanRecord>()
            val broken = AttributeRedaction { throw CancellationException(BROKEN) }
            val recorder = recorderInto(spans) { redaction = broken }
            val span = recorder.start(CHECKOUT)
            span.attribute(key = "a", value = "1")
            span.end(SpanOutcome.Ok)
            spans.single().attributes shouldContainExactly listOf("a" to REDACTED)
            recorder.failures shouldBe 1L
        }

        test("draws secure ids when the entropy throws") {
            val spans = mutableListOf<SpanRecord>()
            val recorder = recorderInto(spans) { entropy = Entropy { error(BROKEN) } }
            repeat(2) { recorder.start(CHECKOUT).end(SpanOutcome.Ok) }
            spans.map { span -> span.context.traceId }.distinct() shouldHaveSize 2
        }

        test("loses the span and nothing else when the sink throws") {
            val recorder = spanRecorder(sink = { error(BROKEN) })
            recorder.traced(CHECKOUT) { 1 } shouldBe 1
            recorder.failures shouldBe 1L
            recorder.toString() shouldBe "SpanRecorder(failures=1)"
        }
    }

    test("an entropy of zeros still gives valid ids") {
        val context = recorderInto(mutableListOf()) { entropy = Entropy { 0L } }.start(CHECKOUT).context
        SpanContext.parse(context.shouldNotBeNull().traceparent).shouldNotBeNull().spanId shouldBe context.spanId
    }
})
