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

import com.davils.kollect.core.fixture.CancellingSpan
import com.davils.kollect.core.fixture.RecordingTracer
import com.davils.kollect.core.fixture.points
import com.davils.kollect.core.fixture.recorderInto
import com.davils.kollect.core.fixture.remoteParent
import com.davils.kollect.core.fixture.testClock
import com.davils.kollect.core.fixture.testRegistry
import com.davils.kollect.core.snapshot.HistogramPoint
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.seconds

private const val DURATION: String = "span.duration"
private const val CHECKOUT: String = "checkout"
private const val RETRY: String = "retry"

class TraceTest : FunSpec({
    test("a metered tracer times every span by operation and outcome") {
        val clock = testClock()
        val registry = testRegistry(clock)
        val delegate = RecordingTracer()
        val tracer = delegate.metered(registry)
        tracer.traced(CHECKOUT, SpanKind.Server) { span ->
            span.attribute(key = "cart", value = "1")
            clock.advanceBy(1.seconds)
        }
        shouldThrow<IllegalStateException> { tracer.traced(CHECKOUT) { error("failed") } }
        val span = tracer.start("payment")
        span.end(SpanOutcome.Ok)
        span.end(SpanOutcome.Error)
        delegate.ended shouldContainExactly listOf(SpanOutcome.Ok, SpanOutcome.Error, SpanOutcome.Ok)
        val points = registry.points(DURATION).map { point -> point as HistogramPoint }
        points.map { point -> point.labels.values } shouldContainExactly
            listOf(listOf(CHECKOUT, "error"), listOf(CHECKOUT, "ok"), listOf("payment", "ok"))
        points[1].sum shouldBe 1.0
    }

    test("a metered tracer passes the parent, the context and the events on") {
        val registry = testRegistry()
        val spans = mutableListOf<SpanRecord>()
        val tracer = recorderInto(spans).metered(registry)
        tracer.traced(CHECKOUT, SpanKind.Client, remoteParent()) { span ->
            span.context?.traceId shouldBe remoteParent().traceId
            span.event(RETRY, mapOf("attempt" to "2"))
        }
        spans.single().parent shouldBe remoteParent()
        spans.single().events.map(SpanEvent::name) shouldContainExactly listOf(RETRY)
        registry.points(DURATION).size shouldBe 1
    }

    test("a metered tracer contains a tracer and a span that fail with a parent") {
        val registry = testRegistry()
        val broken = object : Tracer {
            override fun start(operation: String, kind: SpanKind): Span = error("broken")
        }
        broken.metered(registry).start(CHECKOUT, SpanKind.Client, remoteParent()).context shouldBe null
        val cancelling = object : Tracer {
            override fun start(operation: String, kind: SpanKind): Span = CancellingSpan
        }
        val span = cancelling.metered(registry).start(CHECKOUT, SpanKind.Client, remoteParent())
        span.context shouldBe null
        span.event(RETRY)
        span.end(SpanOutcome.Ok)
        registry.points(DURATION).size shouldBe 1
    }

    test("a tracer written before trace contexts starts its spans without them") {
        val delegate = RecordingTracer()
        val span = delegate.start(CHECKOUT, SpanKind.Client, remoteParent())
        span.context shouldBe null
        span.event(RETRY)
        span.end(SpanOutcome.Ok)
        delegate.ended shouldContainExactly listOf(SpanOutcome.Ok)
        Tracer.start(CHECKOUT, SpanKind.Client, remoteParent()).context shouldBe null
    }

    test("a tracer that throws starts a span that does nothing") {
        val registry = testRegistry()
        val broken = object : Tracer {
            override fun start(operation: String, kind: SpanKind): Span = error("broken")
        }
        val span = broken.metered(registry).start("work")
        span.attribute(key = "a", value = "b")
        span.end(SpanOutcome.Ok)
        Tracer.start("work").end(SpanOutcome.Ok)
        Tracer.traced("work") { span2 -> span2.attribute(key = "a", value = "b") }
        SpanOutcome.Error.label shouldBe "error"
    }
})
