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

package com.davils.kollect.exposition

import com.davils.kollect.exposition.fixture.BrokenLogger
import com.davils.kollect.exposition.fixture.RecordingLogger
import com.davils.kollect.exposition.fixture.counterOf
import com.davils.kollect.exposition.fixture.loggingTo
import com.davils.kollect.exposition.fixture.testRegistry
import com.davils.kollect.exposition.fixture.withoutOwnFamilies
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.string.shouldNotContain
import kotlin.coroutines.cancellation.CancellationException

private const val REQUESTS: String = "app.requests"
private const val BROKEN: String = "broken"

private val failures: List<() -> Throwable> = listOf(
    { IllegalStateException(BROKEN) },
    { CancellationException(BROKEN) },
)

class LoggingSafetyTest : FunSpec({
    test("a logger that throws, even a cancellation, never reaches the exposition") {
        failures.forEach { failure ->
            val failing = loggingTo(RecordingLogger(failure = failure))
            val registry = testRegistry { logging = failing }
            val requests = registry.counterOf(REQUESTS, "method")
            requests.with("GET").increment()
            val written = exposition { logging = failing }.write(ExpositionFormat.OpenMetrics, registry.snapshot())
            written.toString() shouldNotContain BROKEN
        }
    }

    test("a logger whose children cannot be made is counted by the exposition") {
        val broken = loggingTo(BrokenLogger { IllegalStateException(BROKEN) })
        val registry = testRegistry { logging = broken }
        val exposition = exposition { logging = broken }
        exposition.write(ExpositionFormat.PrometheusText, registry.snapshot().withoutOwnFamilies())
        exposition.loggingFailures shouldBeGreaterThan 0L
    }
})
