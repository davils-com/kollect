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

package com.davils.kollect.core

import com.davils.kollect.core.limit.registryLimits
import com.davils.kollect.core.meter.ExplicitBounds
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.snapshot.HistogramPoint
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kollect.core.snapshot.Point
import com.davils.kollect.core.snapshot.SumPoint
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WORKERS: Int = 8
private const val RECORDS: Int = 5_000
private const val SERIES: Int = 500
private const val VALUES: Int = 3
private const val LATENCY: String = "latency"
private const val REQUESTS: String = "requests"

private fun MetricsSnapshot.pointsNamed(name: String): List<Point> {
    val family = family(MetricName.of(name))
    return family.shouldNotBeNull().points
}

private fun MetricsSnapshot.latency(): HistogramPoint {
    val point = pointsNamed(LATENCY).single()
    return point.shouldBeInstanceOf<HistogramPoint>()
}

private fun MetricsSnapshot.requests(): SumPoint {
    val point = pointsNamed(REQUESTS).single()
    return point.shouldBeInstanceOf<SumPoint>()
}

private suspend fun onWorkers(work: (Int) -> Unit) {
    withContext(Dispatchers.Default) {
        coroutineScope { repeat(WORKERS) { worker -> launch { work(worker) } } }
    }
}

class NativeConcurrencyTest : FunSpec({
    test("a counter counts every increment of many threads") {
        val registry = meterRegistry()
        val counter = registry.counter(REQUESTS).orThrow().meter
        onWorkers { repeat(RECORDS) { counter.increment() } }
        registry.snapshot().requests().value shouldBe (WORKERS * RECORDS).toDouble()
    }

    test("a histogram stays consistent while many threads record") {
        val registry = meterRegistry()
        val histogram = registry.histogram(LATENCY) { bounds = ExplicitBounds.of(1.0, 2.0) }.orThrow().meter
        onWorkers { worker ->
            repeat(RECORDS) { index -> histogram.record(((worker + index) % VALUES).toDouble()) }
            val point = registry.snapshot().latency()
            point.bucketCounts.sum() shouldBe point.count
        }
        val final = registry.snapshot().latency()
        final.count shouldBe (WORKERS * RECORDS).toLong()
        final.bucketCounts.sum() shouldBe final.count
    }

    test("series created by many threads are counted exactly and stay within the limit") {
        val registry = meterRegistry { limits = registryLimits { maximumSeriesPerFamily = SERIES } }
        val family = registry.counter(REQUESTS) { labelKeys("id") }.orThrow()
        onWorkers { worker ->
            repeat(SERIES) { index ->
                val id = (worker * SERIES + index) % (SERIES * 2)
                family.with("s$id").increment()
            }
        }
        val points = registry.snapshot().pointsNamed(REQUESTS)
        points.size shouldBe SERIES
        points.sumOf { point -> point.shouldBeInstanceOf<SumPoint>().value } shouldBe (WORKERS * SERIES).toDouble()
    }
})
