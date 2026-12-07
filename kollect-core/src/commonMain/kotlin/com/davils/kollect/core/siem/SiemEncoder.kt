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

package com.davils.kollect.core.siem

import com.davils.kollect.core.Payload
import com.davils.kollect.core.event.HealthEvent
import com.davils.kollect.core.event.RegistryEvent
import com.davils.kollect.core.exposition.LabelRedaction
import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.core.internal.siem.CefLine
import com.davils.kollect.core.internal.siem.EcsLine
import com.davils.kollect.core.internal.siem.EventRecords
import com.davils.kollect.core.internal.siem.SiemRecord
import com.davils.kollect.core.limit.ExpositionLimits
import com.davils.kollect.core.log.MetricLogging
import com.davils.kollect.core.otlp.Ingestion
import com.davils.kollect.core.otlp.Source
import kotlin.time.Instant

/**
 * Writes the events of kollect as lines a SIEM reads: ECS JSON lines or CEF.
 *
 * Every record is one line that ends in a line feed. The encoder escapes every text it writes for the format, so text
 * from a caller, such as a declaration name or a health path, can neither end a line nor add a field; text is cut to
 * 256 characters and written without control characters. Label values never appear in event records.
 *
 * An encoder is immutable and safe to use from many threads.
 *
 * @property device the device the records claim to come from.
 * @property limits the limits of every encoding.
 * @property redaction which label values are redacted.
 * @since 2.1.0
 */
public class SiemEncoder internal constructor(
    public val device: Device,
    public val limits: ExpositionLimits,
    public val redaction: LabelRedaction,
    logging: MetricLogging,
) {
    private val writer: LogWriter = LogWriter(logging)

    /**
     * The calls of the logger of [SiemEncoderBuilder.logging] that threw; such a call never disturbs an encoding.
     *
     * @since 2.1.0
     */
    public val loggingFailures: Long get() = writer.failureCount

    /**
     * Writes a registry event as one record.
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
        val line = when (format) {
            SiemFormat.Ecs -> EcsLine.of(record = record, device = device)
            SiemFormat.Cef -> CefLine.of(record = record, device = device)
        }
        return Payload(line.encodeToByteArray(), format.contentType)
    }
}
