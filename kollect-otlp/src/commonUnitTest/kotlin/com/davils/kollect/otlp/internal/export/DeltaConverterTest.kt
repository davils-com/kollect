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

@file:OptIn(DavilsInternal::class)

package com.davils.kollect.otlp.internal.export

import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.meter.MeasureUnit
import com.davils.kollect.core.meter.MeterKind
import com.davils.kollect.core.name.LabelKey
import com.davils.kollect.core.name.Labels
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.snapshot.FamilySnapshot
import com.davils.kollect.core.snapshot.GaugePoint
import com.davils.kollect.core.snapshot.HistogramPoint
import com.davils.kollect.core.snapshot.InfoPoint
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kollect.core.snapshot.Point
import com.davils.kollect.core.snapshot.StateSetPoint
import com.davils.kollect.core.snapshot.SumPoint
import com.davils.kollect.core.snapshot.Temporality
import com.davils.kollect.otlp.fixture.counterOf
import com.davils.kollect.otlp.fixture.gaugeOf
import com.davils.kollect.otlp.fixture.histogramOf
import com.davils.kollect.otlp.fixture.sumsOf
import com.davils.kollect.otlp.fixture.testClock
import com.davils.kollect.otlp.fixture.testRegistry
import com.davils.kollect.otlp.fixture.withoutOwnFamilies
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val REQUESTS: String = "app.requests"
private const val LATENCY: String = "app.latency"
private const val AMOUNT: Long = 3L
private const val KEY: String = "series"

private val started: Instant = Instant.fromEpochSeconds(1L)
private val restarted: Instant = Instant.fromEpochSeconds(2L)
private val firstAt: Instant = Instant.fromEpochSeconds(3L)
private val secondAt: Instant = Instant.fromEpochSeconds(4L)

private val counter: Descriptor = Descriptor(
    name = MetricName.of(REQUESTS),
    kind = MeterKind.Counter,
    unit = MeasureUnit.NONE,
    description = "",
    labelKeys = listOf(LabelKey.of(KEY)),
)

private fun labels(value: String): Labels = Labels(listOf(LabelKey.of(KEY)), listOf(value))

private fun sum(series: String, value: Double, start: Instant = started): SumPoint =
    SumPoint(labels(series), start, value)

private fun histogram(series: String): HistogramPoint = HistogramPoint(
    labels = labels(series),
    start = started,
    count = 1L,
    sum = 1.0,
    min = 1.0,
    max = 1.0,
    bucketCounts = listOf(1L),
)

private fun snapshotOf(at: Instant, points: List<Point>): MetricsSnapshot =
    MetricsSnapshot(at, listOf(FamilySnapshot(counter, Temporality.Cumulative, points)))

class DeltaConverterTest : FunSpec({
    test("turns cumulative sums and histograms into deltas and keeps gauges") {
        val clock = testClock()
        val registry = testRegistry(clock)
        val requests = registry.counterOf(REQUESTS).meter
        val latency = registry.histogramOf(LATENCY).meter
        registry.gaugeOf("app.queue").meter.set(1.0)
        val converter = DeltaConverter()
        requests.add(AMOUNT)
        latency.record(1.0)
        val first = converter.convert(registry.snapshot().withoutOwnFamilies())
        first.sumsOf(REQUESTS) shouldContainExactly listOf(AMOUNT.toDouble())
        clock.advanceBy(1.seconds)
        requests.increment()
        latency.record(2.0)
        val delta = converter.convert(registry.snapshot().withoutOwnFamilies())
        delta.sumsOf(REQUESTS) shouldContainExactly listOf(1.0)
        val latencies = delta.family(MetricName.of(LATENCY)).shouldNotBeNull()
        val histogram = latencies.points.single().shouldBeInstanceOf<HistogramPoint>()
        histogram.count shouldBe 1L
        histogram.sum shouldBe 2.0
        delta.family(MetricName.of(REQUESTS))?.temporality shouldBe Temporality.Delta
        delta.family(MetricName.of("app.queue"))?.temporality shouldBe Temporality.Cumulative
    }

    test("keeps every point it cannot subtract") {
        val converter = DeltaConverter()
        val first = listOf(
            sum("a", 1.0),
            histogram("b"),
            sum("c", 1.0),
            sum("h", 1.0),
            GaugePoint(labels = labels("d"), start = started, value = 1.0, observedAt = started),
            StateSetPoint(labels("e"), started, 1),
            InfoPoint(labels("f"), started),
        )
        val unchanged = converter.convert(snapshotOf(firstAt, first))
        unchanged.families.single().points shouldBe first
        val changedType = sum("b", AMOUNT.toDouble())
        val restartedSeries = sum("c", 1.0, restarted)
        val becameHistogram = histogram("h")
        val gauge = GaugePoint(labels = labels("d"), start = started, value = 2.0, observedAt = secondAt)
        val stateSet = StateSetPoint(labels("e"), started, 0)
        val info = InfoPoint(labels("f"), started)
        val fresh = sum("g", 1.0)
        val second = listOf(sum("a", AMOUNT.toDouble()), changedType, restartedSeries, gauge, stateSet, info, fresh)
        val converted = converter.convert(snapshotOf(secondAt, second + becameHistogram))
        val subtracted = sum("a", AMOUNT - 1.0, firstAt)
        converted.families.single().points shouldContainExactly
            listOf(subtracted, changedType, restartedSeries, gauge, stateSet, info, fresh, becameHistogram)
    }
})
