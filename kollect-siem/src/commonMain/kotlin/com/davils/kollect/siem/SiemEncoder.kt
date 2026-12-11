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

import com.davils.kollect.core.Payload
import com.davils.kollect.core.event.HealthEvent
import com.davils.kollect.core.event.RegistryEvent
import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.core.log.MetricLogging
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kollect.exposition.ExpositionLimits
import com.davils.kollect.exposition.ExpositionReport
import com.davils.kollect.exposition.ExpositionResult
import com.davils.kollect.exposition.FamilyProblem
import com.davils.kollect.exposition.LabelRedaction
import com.davils.kollect.otlp.Ingestion
import com.davils.kollect.otlp.Source
import com.davils.kollect.siem.internal.EventRecords
import com.davils.kollect.siem.internal.SiemLog
import com.davils.kollect.siem.internal.SiemRecord
import com.davils.kollect.siem.internal.SiemSnapshotWriter
import com.davils.kollect.siem.internal.siemLine
import com.davils.kore.core.annotation.DavilsInternal
import kotlin.time.Instant

/**
 * Writes metric snapshots and the events of kollect as lines a SIEM reads: ECS JSON lines or CEF.
 *
 * Every record is one line that ends in a line feed. The encoder escapes every text it writes for the format, so text
 * from a caller, such as a label value, a declaration name or a health path, can neither end a line nor add a field.
 * Caller text in an event is cut to 256 characters with a visible marker and written without control characters; a
 * label value is written whole, and a family with a label value that cannot be written is refused. Label values never
 * appear in event records.
 *
 * An encoder is immutable and safe to use from many threads.
 *
 * @property device the device the records claim to come from.
 * @property limits the limits of every snapshot encoding; events and ingestions are bounded by construction.
 * @property redaction which label values are redacted.
 * @since 2.1.0
 */
public class SiemEncoder internal constructor(
    public val device: Device,
    public val limits: ExpositionLimits,
    public val redaction: LabelRedaction,
    logging: MetricLogging,
) {
    private val log: SiemLog = SiemLog(LogWriter(logging))

    /**
     * The calls of the logger of [SiemEncoderBuilder.logging] that threw; such a call never disturbs an encoding.
     *
     * @since 2.1.0
     */
    public val loggingFailures: Long get() = log.writer.failureCount

    /**
     * Writes every point of [snapshot] as one record, one line per point, in the order of its families and points.
     *
     * A record carries the time of the snapshot, the family's name, kind and unit, the labels of the point and its
     * values. Labels whose key [redaction] matches are written as `****`. Families in [MetricsSnapshot.unreadable]
     * produce no record.
     *
     * A family is refused, and written without any record, when two of its label keys become the same ECS label key
     * once `.` is replaced by `_` ([FamilyProblem.NameCollision]), or when a label value that is not redacted or one of
     * its state names holds a control character, a lone surrogate, U+2028 LINE SEPARATOR or U+2029 PARAGRAPH SEPARATOR
     * ([FamilyProblem.InvalidText]). Such text is refused rather than changed, so no reader that splits lines on U+2028
     * or U+2029 sees a forged record. Both formats refuse the same families. Every refused family is listed in
     * [ExpositionReport.refused].
     *
     * The whole call is refused, with nothing written, when the points exceed [ExpositionLimits.maximumSeries] or the
     * encoded bytes exceed [ExpositionLimits.maximumBytes] of [limits]; nothing is truncated.
     *
     * Label values are escaped once for the format, so a hostile value can neither end a line nor add a field.
     * The call keeps no state and is safe to make from many threads.
     *
     * @param format the format.
     * @param snapshot the snapshot.
     * @return [ExpositionResult.Written] with the payload in the content type of [format] and the report, or
     *   [ExpositionResult.Refused] that names the limit the call exceeded.
     * @since 2.1.0
     */
    public fun encode(format: SiemFormat, snapshot: MetricsSnapshot): ExpositionResult {
        val writer = SiemSnapshotWriter(format = format, device = device, limits = limits, redaction = redaction)
        val result = writer.write(snapshot)
        log.wrote(format, result)
        return result
    }

    /**
     * Writes a registry event as one record.
     *
     * Caller text, such as a declaration name or a refusal detail, is cut to 256 characters with a visible marker and
     * written without control characters, so the record stays bounded by construction; [limits] does not apply. The
     * call never throws, keeps no state and is safe to make from many threads.
     *
     * @param format the format.
     * @param event the event.
     * @param at the time of the event.
     * @return the payload with the content type of [format].
     * @since 2.1.0
     */
    public fun encode(format: SiemFormat, event: RegistryEvent, at: Instant): Payload =
        payloadOf(format = format, record = EventRecords.of(event = event, at = at))

    /**
     * Writes a health event as one record.
     *
     * The path of the member, which is caller text, is cut to 256 characters with a visible marker and written without
     * control characters, so the record stays bounded by construction; [limits] does not apply. The call never throws,
     * keeps no state and is safe to make from many threads.
     *
     * @param format the format.
     * @param event the event.
     * @param at the time of the event.
     * @return the payload with the content type of [format].
     * @since 2.1.0
     */
    public fun encode(format: SiemFormat, event: HealthEvent, at: Instant): Payload =
        payloadOf(format = format, record = EventRecords.of(event = event, at = at))

    /**
     * Writes the result of an OTLP ingestion as one record.
     *
     * Unlike an event record, this record holds no caller text that is cut to 256 characters with a visible marker:
     * the source has at most 128 characters of ASCII letters, digits, `.`, `_` and `-`, and every other field is a name
     * of kollect or a count. The record is bounded by construction and [limits] does not apply. The call never throws,
     * keeps no state and is safe to make from many threads.
     *
     * @param format the format.
     * @param ingestion the result.
     * @param source the authenticated sender, which the record carries as `kollect.ingestion.source`.
     * @param at the time of the ingestion.
     * @return the payload with the content type of [format].
     * @since 2.1.0
     */
    public fun encode(format: SiemFormat, ingestion: Ingestion, source: Source, at: Instant): Payload =
        payloadOf(format = format, record = EventRecords.of(ingestion = ingestion, source = source, at = at))

    /**
     * Shows the encoder, such as `SiemEncoder(Device(Acme, billing, 4.2.0))`.
     *
     * @return the encoder as text.
     * @since 2.1.0
     */
    override fun toString(): String = "SiemEncoder($device)"

    private fun payloadOf(format: SiemFormat, record: SiemRecord): Payload {
        val line = siemLine(format = format, record = record, device = device)
        return Payload(line.encodeToByteArray(), format.contentType)
    }
}
