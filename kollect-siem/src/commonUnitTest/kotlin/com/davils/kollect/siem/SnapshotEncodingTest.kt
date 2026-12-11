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

package com.davils.kollect.siem

import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.meter.ExplicitBounds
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
import com.davils.kollect.core.snapshot.Unreadability
import com.davils.kollect.core.snapshot.Unreadable
import com.davils.kollect.exposition.ExpositionLimits
import com.davils.kollect.exposition.ExpositionResult
import com.davils.kollect.exposition.FamilyProblem
import com.davils.kollect.exposition.expositionLimits
import com.davils.kollect.siem.fixture.Mode
import com.davils.kollect.siem.fixture.cefFields
import com.davils.kollect.siem.fixture.jsonKeyPaths
import com.davils.kollect.siem.fixture.jsonValue
import com.davils.kollect.siem.fixture.parseJson
import com.davils.kollect.siem.internal.ECS_VERSION
import com.davils.kollect.siem.internal.LINE_SEPARATOR
import com.davils.kollect.siem.internal.PARAGRAPH_SEPARATOR
import com.davils.kollect.siem.internal.SiemText
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.testing.HostileFragments
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Instant

private const val SNAPSHOT_SECONDS: Long = 1_700_000_000L
private const val START_MILLISECONDS: Long = 1_699_999_990_250L
private const val OBSERVED_MILLISECONDS: Long = 1_699_999_999_500L
private const val COUNTER_VALUE: Double = 3.0
private const val GAUGE_VALUE: Double = 21.5
private const val HISTOGRAM_SUM: Double = 1.5
private const val HISTOGRAM_MIN: Double = 0.5
private const val HISTOGRAM_MAX: Double = 1.0
private const val LINE_END: String = "\n"
private const val VALUE: String = "value"
private const val GAUGE: String = "room.temperature"
private const val SECRET: String = "s3cr3t"
private const val NON_ASCII: String = "é中😀"
private const val MAXIMUM_BYTES: String = "maximumBytes"
private const val MAXIMUM_SERIES: String = "maximumSeries"
private const val SERIES_LIMIT: Int = 3
private const val EVERY_KIND: Int = 5
private const val UNWRITABLE: String = "a\u0000b"
private const val CEF_CUMULATIVE: String = "kollect.metric.temporality=Cumulative"
private const val CEF_START_TIME: String = "kollect.metric.start=2023-11-14T22:13:10.250Z"
private const val ECS_LABEL_VALUE: String = "labels.value"
private const val CEF_LABEL_VALUE: String = "kollect.label.value"
private const val STATE: String = "kollect.metric.state"
private const val IDLE: String = "Idle"

private val AT: Instant = Instant.fromEpochSeconds(SNAPSHOT_SECONDS)
private val START: Instant = Instant.fromEpochMilliseconds(START_MILLISECONDS)
private val OBSERVED: Instant = Instant.fromEpochMilliseconds(OBSERVED_MILLISECONDS)
private val DEVICE: Device = Device(vendor = "Acme", product = "billing", version = "4.2.0")
private val SEPARATORS: List<Char> = listOf(LINE_SEPARATOR, PARAGRAPH_SEPARATOR)
private val WRITABLE: List<String> = HostileFragments.all.filter(SiemText::isWritable)

private val encoder: SiemEncoder = siemEncoder { device = DEVICE }

private const val ECS_START: String = """{"@timestamp":"2023-11-14T22:13:20.000Z","ecs":{"version":"$ECS_VERSION"},""" +
    """"event":{"kind":"metric","dataset":"kollect.metrics"},""" +
    """"observer":{"vendor":"Acme","product":"billing","version":"4.2.0"},"""
private const val CEF_START: String = "CEF:0|Acme|billing|4.2.0|metric|Metric point|0|rt=1700000000000 "

private val ECS_GAUGE_PATHS: List<String> = listOf(
    "@timestamp",
    "ecs",
    "ecs.version",
    "event",
    "event.kind",
    "event.dataset",
    "observer",
    "observer.vendor",
    "observer.product",
    "observer.version",
    "labels",
    ECS_LABEL_VALUE,
    "kollect",
    "kollect.metric",
    "kollect.metric.name",
    "kollect.metric.kind",
    "kollect.metric.observed_at",
    "kollect.metric.value",
)

private val CEF_GAUGE_KEYS: List<String> = listOf(
    "rt",
    CEF_LABEL_VALUE,
    "kollect.metric.name",
    "kollect.metric.kind",
    "kollect.metric.observed_at",
    "kollect.metric.value",
)

private fun labelsOf(vararg pairs: Pair<String, String>): Labels {
    val keys = pairs.map { (key, _) -> LabelKey.of(key) }
    return Labels(keys, pairs.map { (_, value) -> value })
}

private fun descriptorOf(
    name: String,
    kind: MeterKind,
    unit: MeasureUnit = MeasureUnit.NONE,
    labelKeys: List<String> = emptyList(),
    bounds: ExplicitBounds? = null,
    states: List<String> = emptyList(),
): Descriptor = Descriptor(
    name = MetricName.of(name),
    kind = kind,
    unit = unit,
    description = "",
    labelKeys = labelKeys.map(LabelKey::of),
    bounds = bounds,
    states = states,
)

private fun familyOf(descriptor: Descriptor, vararg points: Point): FamilySnapshot =
    FamilySnapshot(descriptor, Temporality.Cumulative, points.asList())

private fun snapshotOf(vararg families: FamilySnapshot): MetricsSnapshot = MetricsSnapshot(AT, families.asList())

private fun gaugePoint(labels: Labels): Point =
    GaugePoint(labels = labels, start = START, value = GAUGE_VALUE, observedAt = OBSERVED)

private fun gaugeFamily(vararg labels: Labels): FamilySnapshot {
    val keys = labels.first().keys.map(LabelKey::value)
    val descriptor = descriptorOf(name = GAUGE, kind = MeterKind.Gauge, labelKeys = keys)
    return FamilySnapshot(descriptor, Temporality.Cumulative, labels.map(::gaugePoint))
}

private fun stateFamily(states: List<String>): FamilySnapshot {
    val descriptor = descriptorOf(name = "worker.mode", kind = MeterKind.StateSet, states = states)
    return familyOf(descriptor, StateSetPoint(labels = Labels.EMPTY, start = START, active = 1))
}

private fun histogramPoint(count: Long, min: Double?, max: Double?, buckets: List<Long>): Point = HistogramPoint(
    labels = Labels.EMPTY,
    start = START,
    count = count,
    sum = HISTOGRAM_SUM.takeIf { count > 0L } ?: 0.0,
    min = min,
    max = max,
    bucketCounts = buckets,
)

private fun histogramFamily(point: Point): FamilySnapshot {
    val bounds = ExplicitBounds.of(1.0)
    val descriptor = descriptorOf(
        name = "job.duration",
        kind = MeterKind.Histogram,
        unit = MeasureUnit.SECONDS,
        bounds = bounds,
    )
    return familyOf(descriptor, point)
}

private fun everyKind(): MetricsSnapshot {
    val counter = descriptorOf(name = "http.requests", kind = MeterKind.Counter, labelKeys = listOf("method"))
    val gauge = descriptorOf(name = GAUGE, kind = MeterKind.Gauge, unit = MeasureUnit.CELSIUS)
    val info = descriptorOf(name = "build", kind = MeterKind.Info, labelKeys = listOf("version"))
    val histogram = histogramPoint(count = 2L, min = HISTOGRAM_MIN, max = HISTOGRAM_MAX, buckets = listOf(1L, 1L))
    return snapshotOf(
        familyOf(counter, SumPoint(labels = labelsOf("method" to "GET"), start = START, value = COUNTER_VALUE)),
        familyOf(gauge, gaugePoint(Labels.EMPTY)),
        histogramFamily(histogram),
        stateFamily(Mode.entries.map(Mode::name)),
        familyOf(info, InfoPoint(labels = labelsOf("version" to "1.0"), start = START)),
    )
}

private fun encoderWith(limits: ExpositionLimits): SiemEncoder = siemEncoder {
    device = DEVICE
    this.limits = limits
}

private fun bytesLimited(maximumBytes: Int): SiemEncoder =
    encoderWith(expositionLimits { this.maximumBytes = maximumBytes })

private fun seriesLimited(maximumSeries: Int): SiemEncoder =
    encoderWith(expositionLimits { this.maximumSeries = maximumSeries })

private fun SiemEncoder.written(format: SiemFormat, snapshot: MetricsSnapshot): ExpositionResult.Written =
    encode(format = format, snapshot = snapshot).shouldBeInstanceOf<ExpositionResult.Written>()

private fun SiemEncoder.textOf(format: SiemFormat, snapshot: MetricsSnapshot): String {
    val bytes = written(format, snapshot).payload.copyBytes()
    return bytes.decodeToString()
}

private fun SiemEncoder.refusedLimit(format: SiemFormat, snapshot: MetricsSnapshot): String {
    val result = encode(format = format, snapshot = snapshot)
    return result.shouldBeInstanceOf<ExpositionResult.Refused>().limit
}

private fun problemOf(format: SiemFormat, snapshot: MetricsSnapshot): FamilyProblem {
    val written = encoder.written(format, snapshot)
    written.payload.size shouldBe 0
    val refused = written.report.refused
    return refused.single().problem
}

private fun linesOf(text: String): List<String> = text.split(LINE_END).dropLast(1)

private fun ecsLine(vararg parts: String): String = ECS_START + parts.joinToString(separator = "")

private fun cefLine(vararg fields: String): String = CEF_START + fields.joinToString(separator = " ")

private fun checkHostileLine(format: SiemFormat, fragment: String) {
    val line = encoder.textOf(format, snapshotOf(gaugeFamily(labelsOf(VALUE to fragment))))
    line.indexOf('\n') shouldBe line.length - 1
    SEPARATORS.forEach { separator -> line shouldNotContain separator.toString() }
    when (format) {
        SiemFormat.Ecs -> {
            val document = parseJson(line.removeSuffix(LINE_END))
            jsonValue(document = document, path = ECS_LABEL_VALUE) shouldBe fragment
            jsonKeyPaths(document) shouldBe ECS_GAUGE_PATHS
        }

        SiemFormat.Cef -> {
            val fields = cefFields(line)
            fields[CEF_LABEL_VALUE] shouldBe fragment
            fields.keys.toList() shouldBe CEF_GAUGE_KEYS
        }
    }
}

private fun checkHostileState(format: SiemFormat, fragment: String) {
    val line = encoder.textOf(format, snapshotOf(stateFamily(listOf(IDLE, fragment))))
    line.indexOf('\n') shouldBe line.length - 1
    when (format) {
        SiemFormat.Ecs -> jsonValue(document = parseJson(line.removeSuffix(LINE_END)), path = STATE) shouldBe fragment
        SiemFormat.Cef -> cefFields(line)[STATE] shouldBe fragment
    }
}

class SnapshotEncodingTest : FunSpec({
    test("writes one record per point of every kind") {
        val snapshot = everyKind()
        val ecs = encoder.written(SiemFormat.Ecs, snapshot)
        ecs.payload.contentType shouldBe "application/x-ndjson"
        ecs.report.series shouldBe EVERY_KIND
        ecs.report.families shouldBe EVERY_KIND
        linesOf(ecs.payload.copyBytes().decodeToString()) shouldBe listOf(
            ecsLine(
                """"labels":{"method":"GET"},""",
                """"kollect":{"metric":{"name":"http.requests","kind":"Counter","temporality":"Cumulative",""",
                """"start":"2023-11-14T22:13:10.250Z","value":3}}}""",
            ),
            ecsLine(
                """"kollect":{"metric":{"name":"room.temperature","kind":"Gauge","unit":"Cel",""",
                """"observed_at":"2023-11-14T22:13:19.500Z","value":21.5}}}""",
            ),
            ecsLine(
                """"kollect":{"metric":{"name":"job.duration","kind":"Histogram","unit":"s",""",
                """"temporality":"Cumulative","start":"2023-11-14T22:13:10.250Z","count":2,"sum":1.5,""",
                """"min":0.5,"max":1,"bounds":[1],"bucket_counts":[1,1]}}}""",
            ),
            ecsLine(""""kollect":{"metric":{"name":"worker.mode","kind":"StateSet","state":"Busy"}}}"""),
            ecsLine(""""labels":{"version":"1.0"},"kollect":{"metric":{"name":"build","kind":"Info"}}}"""),
        )
        val cef = encoder.written(SiemFormat.Cef, snapshot)
        cef.payload.contentType shouldBe "text/plain; charset=utf-8"
        cef.report.series shouldBe EVERY_KIND
        linesOf(cef.payload.copyBytes().decodeToString()) shouldBe listOf(
            cefLine(
                "kollect.label.method=GET",
                "kollect.metric.name=http.requests",
                "kollect.metric.kind=Counter",
                CEF_CUMULATIVE,
                CEF_START_TIME,
                "kollect.metric.value=3",
            ),
            cefLine(
                "kollect.metric.name=room.temperature",
                "kollect.metric.kind=Gauge",
                "kollect.metric.unit=Cel",
                "kollect.metric.observed_at=2023-11-14T22:13:19.500Z",
                "kollect.metric.value=21.5",
            ),
            cefLine(
                "kollect.metric.name=job.duration",
                "kollect.metric.kind=Histogram",
                "kollect.metric.unit=s",
                CEF_CUMULATIVE,
                CEF_START_TIME,
                "kollect.metric.count=2",
                "kollect.metric.sum=1.5",
                "kollect.metric.min=0.5",
                "kollect.metric.max=1",
            ),
            cefLine("kollect.metric.name=worker.mode", "kollect.metric.kind=StateSet", "kollect.metric.state=Busy"),
            cefLine("kollect.label.version=1.0", "kollect.metric.name=build", "kollect.metric.kind=Info"),
        )
    }

    test("leaves out min and max of a histogram without values") {
        val empty = histogramPoint(count = 0L, min = null, max = null, buckets = listOf(0L, 0L))
        val snapshot = snapshotOf(histogramFamily(empty))
        SiemFormat.entries.forEach { format ->
            val line = encoder.textOf(format, snapshot)
            listOf("min", "max", "null", "NaN").forEach { word -> line shouldNotContain word }
        }
    }

    test("writes the active state by name") {
        val snapshot = snapshotOf(stateFamily(Mode.entries.map(Mode::name)))
        encoder.textOf(SiemFormat.Ecs, snapshot) shouldContain """"state":"Busy""""
        encoder.textOf(SiemFormat.Cef, snapshot) shouldContain "kollect.metric.state=Busy"
    }

    test("escapes hostile label values exactly once") {
        WRITABLE.forEach { fragment ->
            SiemFormat.entries.forEach { format -> checkHostileLine(format = format, fragment = fragment) }
        }
    }

    test("escapes hostile state names exactly once") {
        WRITABLE.forEach { fragment ->
            SiemFormat.entries.forEach { format -> checkHostileState(format = format, fragment = fragment) }
        }
    }

    test("refuses a family whose label values or states hold a line or paragraph separator") {
        SEPARATORS.forEach { separator ->
            val text = "x${separator}CEF:0|Evil|forged|1|metric|Forged|10|"
            val badLabel = snapshotOf(gaugeFamily(labelsOf(VALUE to text)))
            val badState = snapshotOf(stateFamily(listOf(IDLE, text)))
            SiemFormat.entries.forEach { format ->
                problemOf(format, badLabel) shouldBe FamilyProblem.InvalidText
                problemOf(format, badState) shouldBe FamilyProblem.InvalidText
            }
        }
    }

    test("refuses a family whose labels or states cannot be written") {
        val badLabel = snapshotOf(gaugeFamily(labelsOf(VALUE to UNWRITABLE)))
        val badState = snapshotOf(stateFamily(listOf("Bu\nsy", IDLE)))
        SiemFormat.entries.forEach { format ->
            problemOf(format, badLabel) shouldBe FamilyProblem.InvalidText
            problemOf(format, badState) shouldBe FamilyProblem.InvalidText
        }
    }

    test("refuses a family whose label keys collide for ECS, in both formats") {
        val snapshot = snapshotOf(gaugeFamily(labelsOf("a.b" to "x", "a_b" to "y")))
        SiemFormat.entries.forEach { format -> problemOf(format, snapshot) shouldBe FamilyProblem.NameCollision }
    }

    test("redacts sensitive labels") {
        val secret = snapshotOf(gaugeFamily(labelsOf("api_key" to SECRET)))
        val unwritable = snapshotOf(gaugeFamily(labelsOf("api_key" to UNWRITABLE)))
        val ecs = encoder.textOf(SiemFormat.Ecs, secret)
        ecs shouldContain """"labels":{"api_key":"****"}"""
        ecs shouldNotContain SECRET
        val cef = encoder.textOf(SiemFormat.Cef, secret)
        cef shouldContain "kollect.label.api_key=****"
        cef shouldNotContain SECRET
        SiemFormat.entries.forEach { format -> encoder.textOf(format, unwritable) shouldContain "****" }
    }

    test("writes non-ASCII label values as UTF-8 and counts their bytes") {
        val snapshot = snapshotOf(gaugeFamily(labelsOf(VALUE to NON_ASCII)))
        SiemFormat.entries.forEach { format ->
            val line = encoder.textOf(format, snapshot)
            line shouldContain NON_ASCII
            val size = line.encodeToByteArray().size
            bytesLimited(size).written(format, snapshot).payload.size shouldBe size
            bytesLimited(size - 1).refusedLimit(format, snapshot) shouldBe MAXIMUM_BYTES
        }
    }

    test("refuses the whole call past maximumSeries") {
        val family = gaugeFamily(labelsOf(VALUE to "a"), labelsOf(VALUE to "b"), labelsOf(VALUE to "c"))
        val snapshot = snapshotOf(family)
        SiemFormat.entries.forEach { format ->
            seriesLimited(SERIES_LIMIT).written(format, snapshot).report.series shouldBe SERIES_LIMIT
            seriesLimited(SERIES_LIMIT - 1).refusedLimit(format, snapshot) shouldBe MAXIMUM_SERIES
        }
    }

    test("writes the families after a refused one") {
        val snapshot = snapshotOf(
            gaugeFamily(labelsOf(VALUE to UNWRITABLE)),
            stateFamily(Mode.entries.map(Mode::name)),
        )
        SiemFormat.entries.forEach { format ->
            val written = encoder.written(format, snapshot)
            linesOf(written.payload.copyBytes().decodeToString()).size shouldBe 1
            val report = written.report
            report.families shouldBe 1
            report.refused.size shouldBe 1
            report.refused.single().name shouldBe MetricName.of(GAUGE)
        }
    }

    test("writes no record for an unreadable family") {
        val unreadable = Unreadable(name = MetricName.of(GAUGE), reason = Unreadability.Stalled)
        val snapshot = MetricsSnapshot(AT, emptyList(), listOf(unreadable))
        SiemFormat.entries.forEach { format ->
            val written = encoder.written(format, snapshot)
            written.payload.size shouldBe 0
            written.report.families shouldBe 0
        }
    }

    test("writes nothing for an empty or fully refused snapshot") {
        val refused = snapshotOf(gaugeFamily(labelsOf(VALUE to UNWRITABLE)))
        listOf(snapshotOf(), refused).forEach { snapshot ->
            SiemFormat.entries.forEach { format ->
                val written = encoder.written(format, snapshot)
                written.payload.size shouldBe 0
                written.report.families shouldBe 0
            }
        }
    }
})
