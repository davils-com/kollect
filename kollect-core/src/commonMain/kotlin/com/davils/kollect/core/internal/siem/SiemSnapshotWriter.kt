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

import com.davils.kollect.core.Payload
import com.davils.kollect.core.exposition.ExpositionReport
import com.davils.kollect.core.exposition.ExpositionResult
import com.davils.kollect.core.exposition.FamilyProblem
import com.davils.kollect.core.exposition.LabelRedaction
import com.davils.kollect.core.exposition.RefusedFamily
import com.davils.kollect.core.internal.exposition.BoundedBytes
import com.davils.kollect.core.internal.text.TextRules
import com.davils.kollect.core.limit.ExpositionLimits
import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.siem.Device
import com.davils.kollect.core.siem.SiemFormat
import com.davils.kollect.core.snapshot.FamilySnapshot
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedSet
import kotlin.time.Instant

internal class SiemSnapshotWriter(
    private val format: SiemFormat,
    private val device: Device,
    private val limits: ExpositionLimits,
    private val redaction: LabelRedaction,
) {
    private val bytes: BoundedBytes = BoundedBytes(limits.maximumBytes)
    private val refused: MutableList<RefusedFamily> = mutableListOf()
    private var families: Int = 0
    private var series: Int = 0
    private var exceeded: String? = null

    fun write(snapshot: MetricsSnapshot): ExpositionResult {
        val pending = snapshot.families.asSequence().takeWhile { exceeded == null }
        pending.forEach { family -> writeFamily(family = family, at = snapshot.timestamp) }
        val limit = exceeded
        if (limit != null) return ExpositionResult.Refused(limit)
        val report = ExpositionReport(families = families, series = series, refused = refused)
        return ExpositionResult.Written(Payload(bytes.toByteArray(), format.contentType), report)
    }

    private fun writeFamily(family: FamilySnapshot, at: Instant) {
        val descriptor = family.descriptor
        if (hasCollidingKeys(descriptor)) return refuse(family, FamilyProblem.NameCollision)
        val records = family.points.map { point ->
            PointRecords.of(
                descriptor = descriptor,
                temporality = family.temporality,
                point = point,
                at = at,
                redaction = redaction,
            )
        }
        if (hasInvalidText(descriptor, records)) return refuse(family, FamilyProblem.InvalidText)
        accept(records)
    }

    private fun hasCollidingKeys(descriptor: Descriptor): Boolean {
        val keys = descriptor.labelKeys
        val translated = OrderedSet(keys.map(SiemEscaping::ecsLabelKey))
        return translated.size != keys.size
    }

    private fun hasInvalidText(descriptor: Descriptor, records: List<SiemRecord>): Boolean {
        val values = records.flatMap { record -> record.labels.map(Pair<*, String>::second) }
        return (values + descriptor.states).any { text -> TextRules.firstInvalidIndex(text) >= 0 }
    }

    private fun accept(records: List<SiemRecord>) {
        series += records.size
        if (series > limits.maximumSeries) return exceed("maximumSeries")
        val text = records.joinToString(separator = "", transform = ::lineOf)
        if (!bytes.append(text)) return exceed("maximumBytes")
        families += 1
    }

    private fun lineOf(record: SiemRecord): String = when (format) {
        SiemFormat.Ecs -> EcsLine.of(record = record, device = device)
        SiemFormat.Cef -> CefLine.of(record = record, device = device)
    }

    private fun refuse(family: FamilySnapshot, problem: FamilyProblem) {
        refused.add(RefusedFamily(family.descriptor.name, problem))
    }

    private fun exceed(limit: String) {
        exceeded = limit
    }
}
