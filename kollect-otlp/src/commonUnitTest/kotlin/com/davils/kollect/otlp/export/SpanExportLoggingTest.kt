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

import com.davils.kollect.otlp.fixture.GatedTransport
import com.davils.kollect.otlp.fixture.RecordingLogger
import com.davils.kollect.otlp.fixture.ScriptedTransport
import com.davils.kollect.otlp.fixture.loggingTo
import com.davils.kollect.otlp.fixture.number
import com.davils.kollect.otlp.fixture.spanOf
import com.davils.kollect.otlp.fixture.text
import com.davils.kollect.otlp.resource
import com.davils.konfetti.core.bus.Entropy
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

private const val SPANS: String = "kollect.export.spans"
private const val SECRET: String = "visible-nowhere"
private const val LIMIT_AND_MORE: Int = 100
private const val RECORDS: Long = 3L
private const val DROPPED: String = "An exporter dropped spans"

private val LONG = 1.hours

private fun CoroutineScope.exporterOf(
    transport: Transport,
    logger: RecordingLogger,
    configure: SpanExporterBuilder.() -> Unit = {},
): SpanExporter = spanExporter(scope = this, resource = resource("shop"), transport = transport) {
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

class SpanExportLoggingTest : FunSpec({
    coroutineTestScope = true

    test("an exporter counts spans on the child export and never shows one") {
        withScope {
            val logger = RecordingLogger()
            val exporter = exporterOf(ScriptedTransport(listOf(Delivery.Accepted(rejectedPoints = 1L))), logger)
            repeat(2) { exporter.accept(spanOf(operation = SECRET, attributes = listOf("k" to SECRET))) }
            exporter.shutdown(LONG)
            logger.lines shouldContainExactly listOf(
                "Info kollect.export: An exporter started",
                "Debug kollect.export: An exporter encoded spans",
                "Warn kollect.export: The receiver accepted a request and rejected some of its spans",
                "Info kollect.export: An exporter shut down",
            )
            logger.single("An exporter started").text("kollect.export.temporality") shouldBe null
            logger.single("An exporter encoded spans").number(SPANS) shouldBe 2L
            val partial = logger.single("The receiver accepted a request and rejected some of its spans")
            partial.number("kollect.export.rejected_spans") shouldBe 1L
            logger.records.any { record -> SECRET in record.toString() } shouldBe false
            exporter.loggingFailures shouldBe 0L
        }
    }

    test("spans dropped by a full queue are one record, not one each") {
        withScope {
            val logger = RecordingLogger()
            val exporter = exporterOf(GatedTransport(), logger) {
                limits = spanExportLimits { maximumQueuedSpans = 1 }
            }
            repeat(LIMIT_AND_MORE) { exporter.accept(spanOf()) }
            logger.of(DROPPED).size shouldBe 0
            exporter.shutdown(1.seconds)
            val [overflow, late] = logger.of(DROPPED)
            overflow.level shouldBe LogLevel.Warn
            overflow.number(SPANS) shouldBe LIMIT_AND_MORE - 1L
            overflow.text("kollect.export.drop_reason") shouldBe "QueueFull"
            late.text("kollect.export.drop_reason") shouldBe "ShutdownDeadline"
            logger.single("An exporter shut down and dropped spans").number("kollect.export.pending") shouldBe 1L
        }
    }

    test("a flush that times out and an entropy of the application are warnings") {
        withScope {
            val logger = RecordingLogger()
            val exporter = exporterOf(GatedTransport(), logger) { entropy = Entropy { 0L } }
            exporter.accept(spanOf())
            exporter.flush(1.seconds)
            logger.single("A flush of an exporter timed out").level shouldBe LogLevel.Warn
            logger.single("An exporter does not use the secure entropy of the platform").level shouldBe LogLevel.Warn
        }
    }

    test("a logger that throws disturbs no export and is counted") {
        withScope {
            val logger = RecordingLogger(failure = { IllegalStateException("broken") })
            val exporter = exporterOf(ScriptedTransport(listOf(Delivery.Accepted())), logger)
            exporter.accept(spanOf())
            exporter.flush(LONG).delivered shouldBe 1L
            exporter.loggingFailures shouldBe RECORDS
        }
    }
})
