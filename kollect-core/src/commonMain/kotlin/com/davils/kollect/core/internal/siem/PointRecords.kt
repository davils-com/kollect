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

package com.davils.kollect.core.internal.siem

import com.davils.kollect.core.exposition.LabelRedaction
import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.name.LabelKey
import com.davils.kollect.core.name.Labels
import com.davils.kollect.core.snapshot.GaugePoint
import com.davils.kollect.core.snapshot.HistogramPoint
import com.davils.kollect.core.snapshot.InfoPoint
import com.davils.kollect.core.snapshot.Point
import com.davils.kollect.core.snapshot.StateSetPoint
import com.davils.kollect.core.snapshot.SumPoint
import com.davils.kollect.core.snapshot.Temporality
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.time.Instant

private const val DATASET: String = "kollect.metrics"
private const val ACTION: String = "metric"
private const val TITLE: String = "Metric point"
private const val SEVERITY: Int = 0
private const val METRIC: String = "metric"
private const val TEMPORALITY: String = "temporality"
private const val START: String = "start"
private const val VALUE: String = "value"

internal object PointRecords {
    fun of(
        descriptor: Descriptor,
        temporality: Temporality,
        point: Point,
        at: Instant,
        redaction: LabelRedaction,
    ): SiemRecord {
        val values = valuesOf(descriptor = descriptor, temporality = temporality, point = point)
        return SiemRecord(
            at = at,
            kind = RecordKind.Metric,
            dataset = DATASET,
            action = ACTION,
            title = TITLE,
            severity = SEVERITY,
            outcome = null,
            labels = labelsOf(labels = point.labels, redaction = redaction),
            fields = listOf(SiemField.Group(name = METRIC, fields = identityOf(descriptor) + values)),
        )
    }

    private fun labelsOf(labels: Labels, redaction: LabelRedaction): List<Pair<LabelKey, String>> =
        labels.keys.zip(labels.values) { key, value ->
            val written = SafeText.REDACTED.takeIf { redaction.redacts(key) } ?: value
            key to written
        }

    private fun identityOf(descriptor: Descriptor): List<SiemField> {
        val unit = descriptor.unit.ucum
        val unitField = text(name = "unit", value = unit).takeIf { unit.isNotEmpty() }
        val name = text(name = "name", value = descriptor.name.value)
        return listOfNotNull(name, text(name = "kind", value = descriptor.kind.name), unitField)
    }

    private fun valuesOf(descriptor: Descriptor, temporality: Temporality, point: Point): List<SiemField> =
        when (point) {
            is SumPoint -> sum(temporality = temporality, point = point)
            is GaugePoint -> gauge(point)
            is HistogramPoint -> histogram(descriptor = descriptor, temporality = temporality, point = point)
            is StateSetPoint -> listOf(text(name = "state", value = descriptor.states[point.active]))
            is InfoPoint -> emptyList()
        }

    private fun sum(temporality: Temporality, point: SumPoint): List<SiemField> = listOf(
        text(name = TEMPORALITY, value = temporality.name),
        instant(name = START, at = point.start),
        decimal(name = VALUE, value = point.value),
    )

    private fun gauge(point: GaugePoint): List<SiemField> = listOf(
        instant(name = "observed_at", at = point.observedAt),
        decimal(name = VALUE, value = point.value),
    )

    private fun histogram(descriptor: Descriptor, temporality: Temporality, point: HistogramPoint): List<SiemField> =
        listOfNotNull(
            text(name = TEMPORALITY, value = temporality.name),
            instant(name = START, at = point.start),
            SiemField.Whole(name = "count", value = point.count),
            decimal(name = "sum", value = point.sum),
            point.min?.let { min -> decimal(name = "min", value = min) },
            point.max?.let { max -> decimal(name = "max", value = max) },
            SiemField.DecimalList(name = "bounds", values = descriptor.boundValues),
            SiemField.WholeList(name = "bucket_counts", values = point.bucketCounts),
        )

    private fun text(name: String, value: String): SiemField = SiemField.Text(name = name, value = value)

    private fun instant(name: String, at: Instant): SiemField = text(name = name, value = SiemTimestamps.iso(at))

    private fun decimal(name: String, value: Double): SiemField = SiemField.Decimal(name = name, value = value)
}
