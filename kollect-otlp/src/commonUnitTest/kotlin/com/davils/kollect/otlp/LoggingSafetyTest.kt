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

import com.davils.kollect.otlp.export.Delivery
import com.davils.kollect.otlp.export.metricExporter
import com.davils.kollect.otlp.fixture.BrokenLogger
import com.davils.kollect.otlp.fixture.ScriptedTransport
import com.davils.kollect.otlp.fixture.loggingTo
import com.davils.kollect.otlp.fixture.testClock
import com.davils.kollect.otlp.fixture.testRegistry
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeGreaterThan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlin.time.Duration.Companion.hours

private const val BROKEN: String = "broken"

class LoggingSafetyTest : FunSpec({
    coroutineTestScope = true

    test("a logger whose children cannot be made is counted by the ingestion") {
        val broken = loggingTo(BrokenLogger { IllegalStateException(BROKEN) })
        val ingestion = otlpIngestion(testClock()) { logging = broken }
        ingestion.ingest(Source.of("tenant-1"), "application/x-protobuf", ByteArray(0))
        ingestion.loggingFailures shouldBeGreaterThan 0L
    }

    test("a logger whose children cannot be made is counted by the exporter") {
        val broken = loggingTo(BrokenLogger { IllegalStateException(BROKEN) })
        val registry = testRegistry { logging = broken }
        val scope = CoroutineScope(coroutineContext + Job())
        val exporter = metricExporter(
            scope = scope,
            registry = registry,
            resource = resource("shop"),
            transport = ScriptedTransport(listOf(Delivery.Accepted())),
        ) {
            interval = 1.hours
            logging = broken
        }
        exporter.flush(1.hours)
        exporter.loggingFailures shouldBeGreaterThan 0L
        scope.cancel()
    }
})
