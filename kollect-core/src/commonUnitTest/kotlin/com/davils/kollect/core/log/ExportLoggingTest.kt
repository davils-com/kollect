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
import com.davils.kollect.core.export.Delivery
import com.davils.kollect.core.export.ExportObserver
import com.davils.kollect.core.export.ExporterBuilder
import com.davils.kollect.core.export.MetricExporter
import com.davils.kollect.core.export.Transport
import com.davils.kollect.core.export.metricExporter
import com.davils.kollect.core.filter.MeterFilter
import com.davils.kollect.core.fixture.FailingOnce
import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.ScriptedTransport
import com.davils.kollect.core.fixture.counterOf
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.number
import com.davils.kollect.core.fixture.testRegistry
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.otlp.resource
import com.davils.konfetti.core.bus.Entropy
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.record.LogValue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private const val DROPPED: String = "An exporter dropped points"
private const val DROP_REASON: String = "kollect.export.drop_reason"
private const val FAILURE_TYPE: String = "error.type"
private const val BROKEN: String = "broken"

private val INTERVAL = 1.seconds
private val LONG = 1.hours

private fun registryWithRequests(): MeterRegistry {
    val registry = testRegistry { filter(MeterFilter.denyPrefix("kollect.")) }
    registry.counterOf("app.requests").meter.increment()
    return registry
}

private fun CoroutineScope.exporterOf(
    transport: Transport,
    logger: RecordingLogger,
    configure: ExporterBuilder.() -> Unit = {},
): MetricExporter = metricExporter(
    scope = this,
    registry = registryWithRequests(),
    resource = resource("shop"),
    transport = transport,
) {
    interval = LONG
    logging = loggingTo(logger)
    configure()
}

private suspend fun withScope(block: suspend CoroutineScope.() -> Unit) {
    val scope = CoroutineScope(currentCoroutineContext() + Job())
    try {
        scope.block()
    } finally {
        scope.cancel()
    }
}

class ExportLoggingTest : FunSpec({
    coroutineTestScope = true

    test("an exporter writes its start, its snapshots and its deliveries to the child export") {
        withScope {
            val logger = RecordingLogger()
            val exporter = exporterOf(ScriptedTransport(listOf(Delivery.Accepted())), logger)
            exporter.flush(LONG)
            logger.lines shouldContainAll listOf(
                "Info kollect.export: An exporter started",
                "Debug kollect.export: An exporter encoded a snapshot",
                "Debug kollect.export: An exporter delivered a request",
            )
            val started = logger.single("An exporter started")
            started.text("kollect.export.temporality") shouldBe "Cumulative"
            started.fields["kollect.export.interval"].shouldBeInstanceOf<LogValue.Elapsed>().duration shouldBe LONG
            val encoded = logger.single("An exporter encoded a snapshot")
            encoded.number("kollect.export.points") shouldBe 1L
            encoded.number("kollect.export.requests") shouldBe 1L
            logger.single("An exporter delivered a request").number("kollect.export.rejected_points") shouldBe 0L
            logger.of("An exporter does not use the secure entropy of the platform").size shouldBe 0
            exporter.loggingFailures shouldBe 0L
        }
    }

    test("a receiver that rejects some points is a warning") {
        withScope {
            val logger = RecordingLogger()
            exporterOf(ScriptedTransport(listOf(Delivery.Accepted(rejectedPoints = 1L))), logger).flush(LONG)
            val partial = logger.single("The receiver accepted a request and rejected some of its points")
            partial.level shouldBe LogLevel.Warn
            partial.number("kollect.export.rejected_points") shouldBe 1L
        }
    }

    test("a failing transport, observer or entropy and the retries are written with the type of the failure") {
        withScope {
            val logger = RecordingLogger()
            exporterOf(FailingOnce(), logger) {
                entropy = Entropy { error(BROKEN) }
                observer = ExportObserver { error(BROKEN) }
            }.flush(LONG)
            val transport = logger.single("The transport of an exporter failed")
            transport.level shouldBe LogLevel.Warn
            transport.number("kollect.export.attempt") shouldBe 1L
            transport.text(FAILURE_TYPE) shouldBe "IllegalStateException"
            transport.text("kollect.hook.type") shouldBe "FailingOnce"
            logger.single("An exporter retries a request").level shouldBe LogLevel.Info
            logger.single("The entropy of an exporter failed").level shouldBe LogLevel.Warn
            logger.of("The observer of an exporter failed").size shouldBe 2
            logger.single("An exporter does not use the secure entropy of the platform").level shouldBe LogLevel.Warn
        }
    }

    test("a drop is a warning unless a newer snapshot replaced the request") {
        withScope {
            val logger = RecordingLogger()
            exporterOf(ScriptedTransport(listOf(Delivery.Rejected)), logger).flush(LONG)
            val rejected = logger.single(DROPPED)
            rejected.level shouldBe LogLevel.Warn
            rejected.text(DROP_REASON) shouldBe "Rejected"
            val replaced = RecordingLogger()
            val exporter = exporterOf(ScriptedTransport(listOf(null, Delivery.Accepted())), replaced)
            exporter.flush(INTERVAL)
            exporter.flush(LONG)
            val superseded = replaced.single(DROPPED)
            superseded.level shouldBe LogLevel.Info
            superseded.text(DROP_REASON) shouldBe "Superseded"
            replaced.single("A flush of an exporter timed out").level shouldBe LogLevel.Warn
        }
    }

    test("a shutdown is a warning only when it drops points") {
        withScope {
            val clean = RecordingLogger()
            exporterOf(ScriptedTransport(listOf(Delivery.Accepted())), clean).shutdown(LONG)
            clean.single("An exporter shut down").level shouldBe LogLevel.Info
            val lossy = RecordingLogger()
            exporterOf(ScriptedTransport(listOf(null)), lossy).shutdown(INTERVAL)
            val shutDown = lossy.single("An exporter shut down and dropped points")
            shutDown.level shouldBe LogLevel.Warn
            shutDown.number("kollect.export.pending") shouldBe 1L
        }
    }
})
