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

package com.davils.kollect.core.log

import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.binder.bindBusMetrics
import com.davils.kollect.core.binder.jobMonitor
import com.davils.kollect.core.binder.metered
import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.RecordingTracer
import com.davils.kollect.core.fixture.RefusingDispatcher
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.number
import com.davils.kollect.core.fixture.testRegistry
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.trace.Span
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.Tracer
import com.davils.kollect.core.trace.metered
import com.davils.konfetti.testing.testEventBus
import com.davils.kore.kheck.LogLevel
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.coroutines.EmptyCoroutineContext

private const val BOUND: String = "A binder was bound to the registry"
private const val BINDER: String = "kollect.binder"
private const val WORK: String = "work"
private const val BROKEN: String = "broken"
private const val SPANS: Int = 3
private const val TRACER_FAILED: String = "A tracer could not start a span; its later failures are not logged"
private const val SPAN_FAILED: String = "A span of a tracer failed; later failures of its spans are not logged"
private const val BUS_FAMILIES: Long = 16L

private fun loggedRegistry(logger: RecordingLogger): MeterRegistry = testRegistry { logging = loggingTo(logger) }

class BinderLoggingTest : FunSpec({
    coroutineTestScope = true

    test("the bus binder is written when it is bound and once when it is closed") {
        val logger = RecordingLogger()
        val scope = CoroutineScope(coroutineContext + Job())
        val registry = loggedRegistry(logger)
        registry.bindBusMetrics(testEventBus(scope)).use { binding -> binding.close() }
        val bound = logger.single(BOUND)
        bound.line shouldBe "Info kollect.binders: $BOUND"
        bound.text(BINDER) shouldBe "bus"
        bound.number("kollect.families") shouldBe BUS_FAMILIES
        logger.single("A binder was closed").text(BINDER) shouldBe "bus"
        scope.cancel()
    }

    test("a metered dispatcher is written when it is bound and when it refuses a task") {
        val logger = RecordingLogger()
        val dispatcher = RefusingDispatcher.metered(loggedRegistry(logger), "refusing")
        shouldThrow<IllegalStateException> { dispatcher.dispatch(EmptyCoroutineContext) { } }
        logger.single(BOUND).text(BINDER) shouldBe "dispatcher"
        val refused = logger.single("A metered dispatcher could not dispatch a task")
        refused.level shouldBe LogLevel.Warn
        refused.text("kollect.binder.dispatcher") shouldBe "refusing"
    }

    test("a job monitor writes every ended job, a failed one at debug") {
        val logger = RecordingLogger()
        val monitor = loggedRegistry(logger).jobMonitor("imports")
        val scope = CoroutineScope(coroutineContext + Job())
        monitor.watch(scope.launch { }).join()
        val waiting = monitor.watch(scope.launch { CompletableDeferred<Unit>().await() })
        waiting.cancel()
        waiting.join()
        val failing = CoroutineScope(coroutineContext + SupervisorJob())
        monitor.watch(failing.launch(CoroutineExceptionHandler { _, _ -> }) { error("failed") }).join()
        logger.single(BOUND).text(BINDER) shouldBe "jobs"
        val ended = logger.of("A watched job ended")
        ended.map { record -> record.text("kollect.binder.outcome") } shouldContainExactly
            listOf("completed", "cancelled", "failed")
        ended.map { record -> record.level } shouldContainExactly listOf(LogLevel.Trace, LogLevel.Trace, LogLevel.Debug)
        ended.first().text("kollect.binder.monitor") shouldBe "imports"
        scope.cancel()
        failing.cancel()
    }

    test("a tracer whose family is refused is not written as bound") {
        val logger = RecordingLogger()
        val registry = loggedRegistry(logger)
        registry.gauge("span.duration")
        shouldThrow<IllegalStateException> { RecordingTracer().metered(registry) }
        logger.of(BOUND).size shouldBe 0
    }

    test("a failing tracer and its failing spans are each written once, without the operation") {
        val logger = RecordingLogger()
        val registry = loggedRegistry(logger)
        val broken = object : Tracer {
            override fun start(operation: String, kind: SpanKind): Span = error(BROKEN)
        }
        val fallback = broken.metered(registry)
        fallback.start(WORK).end(SpanOutcome.Ok)
        fallback.start(WORK)
        val recording = RecordingTracer().metered(registry)
        repeat(SPANS) { recording.start(WORK).attribute(key = "a", value = "b") }
        logger.of(BOUND).map { record -> record.text(BINDER) } shouldContainExactly listOf("tracer", "tracer")
        val tracer = logger.single(TRACER_FAILED)
        tracer.level shouldBe LogLevel.Warn
        tracer.text("error.type") shouldBe "IllegalStateException"
        val span = logger.single(SPAN_FAILED)
        span.level shouldBe LogLevel.Warn
        val failures = logger.of(TRACER_FAILED) + logger.of(SPAN_FAILED)
        failures.forEach { record ->
            record.fields.values.forEach { value -> value.toString() shouldNotContain WORK }
        }
    }
})
