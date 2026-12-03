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

import com.davils.kheck.api.LogLevel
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
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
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
private const val OPERATION: String = "kollect.binder.operation"
private const val WORK: String = "work"
private const val BROKEN: String = "broken"
private const val BUS_FAMILIES: Long = 16L

private fun loggedRegistry(logger: RecordingLogger): MeterRegistry = testRegistry { logging = loggingTo(logger) }

class BinderLoggingTest : FunSpec({
    coroutineTestScope = true

    test("the bus binder is written when it is bound and when it is closed") {
        val logger = RecordingLogger()
        val scope = CoroutineScope(coroutineContext + Job())
        val registry = loggedRegistry(logger)
        registry.bindBusMetrics(testEventBus(scope)).use { }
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

    test("a failing tracer or span is a warning with the operation and the type of the hook") {
        val logger = RecordingLogger()
        val registry = loggedRegistry(logger)
        val broken = object : Tracer {
            override fun start(operation: String, kind: SpanKind): Span = error(BROKEN)
        }
        val fallback = broken.metered(registry).start(WORK)
        fallback.end(SpanOutcome.Ok)
        val recording = RecordingTracer().metered(registry)
        val failing = recording.start(WORK)
        failing.attribute(key = "a", value = "b")
        logger.of(BOUND).map { record -> record.text(BINDER) } shouldContainExactly listOf("tracer", "tracer")
        val tracer = logger.single("A tracer could not start a span")
        tracer.level shouldBe LogLevel.Warn
        tracer.text(OPERATION) shouldBe WORK
        tracer.text("error.type") shouldBe "IllegalStateException"
        val span = logger.single("A span of a tracer failed")
        span.level shouldBe LogLevel.Warn
        span.text(OPERATION) shouldBe WORK
    }
})
