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

package com.davils.kollect.core.log

import com.davils.kollect.core.Payload
import com.davils.kollect.core.Refusal
import com.davils.kollect.core.event.HealthEvent
import com.davils.kollect.core.event.RegistryEvent
import com.davils.kollect.core.exposition.ExpositionResult
import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.counts
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.number
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.fixture.texts
import com.davils.kollect.core.health.HealthStatus
import com.davils.kollect.core.limit.expositionLimits
import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.meter.MeasureUnit
import com.davils.kollect.core.meter.MeterKind
import com.davils.kollect.core.name.LabelKey
import com.davils.kollect.core.name.Labels
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.otlp.IngestVerdict
import com.davils.kollect.core.otlp.Ingestion
import com.davils.kollect.core.otlp.Source
import com.davils.kollect.core.siem.Device
import com.davils.kollect.core.siem.SiemEncoder
import com.davils.kollect.core.siem.SiemFormat
import com.davils.kollect.core.siem.siemEncoder
import com.davils.kollect.core.snapshot.FamilySnapshot
import com.davils.kollect.core.snapshot.GaugePoint
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kollect.core.snapshot.Temporality
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Instant

private const val SNAPSHOT_SECONDS: Long = 1_700_000_000L
private const val SMALL: Int = 10
private const val QUEUE_SIZE: String = "queue.size"
private const val BAD_FAMILY: String = "bad.family"
private const val SECRET_VALUE: String = "s3cr3t-value"
private const val FORMAT: String = "kollect.siem.format"
private const val RECORDS: String = "kollect.siem.records"
private const val COUNT: String = "kollect.count"
private const val WRITTEN: String = "SIEM records were written"
private const val FAMILIES_REFUSED: String = "SIEM records left out families they could not write"
private const val REFUSED: String = "SIEM records were refused because they exceed a limit"

private val AT: Instant = Instant.fromEpochSeconds(SNAPSHOT_SECONDS)
private val DEVICE: Device = Device(vendor = "Acme", product = "billing", version = "4.2.0")

private fun gauge(name: String, labels: Labels): FamilySnapshot {
    val descriptor = Descriptor(
        name = MetricName.of(name),
        kind = MeterKind.Gauge,
        unit = MeasureUnit.NONE,
        description = "",
        labelKeys = labels.keys,
    )
    val point = GaugePoint(labels = labels, start = AT, value = 1.0, observedAt = AT)
    return FamilySnapshot(descriptor, Temporality.Cumulative, listOf(point))
}

private fun plain(name: String): FamilySnapshot = gauge(name, Labels.EMPTY)

private fun colliding(name: String): FamilySnapshot =
    gauge(name, Labels(listOf(LabelKey.of("a.b"), LabelKey.of("a_b")), listOf("x", "y")))

private fun snapshotOf(vararg families: FamilySnapshot): MetricsSnapshot = MetricsSnapshot(AT, families.asList())

private fun encoderTo(logger: RecordingLogger): SiemEncoder = siemEncoder {
    device = DEVICE
    logging = loggingTo(logger)
}

class SiemLoggingTest : FunSpec({
    test("a written snapshot logs one debug record and one warning for refused families") {
        val logger = RecordingLogger()
        val encoder = encoderTo(logger)
        val result = encoder.encode(SiemFormat.Ecs, snapshotOf(plain(QUEUE_SIZE), colliding(BAD_FAMILY)))
        val bytes = result.shouldBeInstanceOf<ExpositionResult.Written>().payload.size
        logger.lines shouldContainExactly listOf(
            "Debug kollect.siem: $WRITTEN",
            "Warn kollect.siem: $FAMILIES_REFUSED",
        )
        val written = logger.single(WRITTEN)
        written.text(FORMAT) shouldBe "Ecs"
        written.number(RECORDS) shouldBe 1L
        written.number("kollect.families") shouldBe 1L
        written.number("kollect.bytes") shouldBe bytes.toLong()
        written.number(COUNT) shouldBe 1L
        val refused = logger.single(FAMILIES_REFUSED)
        refused.number(COUNT) shouldBe 1L
        refused.counts("kollect.exposition.problems") shouldBe mapOf("NameCollision" to 1L)
        refused.texts("kollect.exposition.refused_families") shouldContainExactly listOf(BAD_FAMILY)
        encoder.loggingFailures shouldBe 0L
    }

    test("a refused family of a silenced prefix is not warned about") {
        val logger = RecordingLogger()
        val encoder = siemEncoder {
            device = DEVICE
            logging = loggingTo(logger) { silence(BAD_FAMILY) }
        }
        encoder.encode(SiemFormat.Cef, snapshotOf(plain(QUEUE_SIZE), colliding(BAD_FAMILY)))
        logger.of(FAMILIES_REFUSED).size shouldBe 0
    }

    test("a refused snapshot logs one warning with the limit") {
        val logger = RecordingLogger()
        val encoder = siemEncoder {
            device = DEVICE
            limits = expositionLimits { maximumBytes = SMALL }
            logging = loggingTo(logger)
        }
        encoder.encode(SiemFormat.Cef, snapshotOf(plain(QUEUE_SIZE)))
        logger.lines shouldContainExactly listOf("Warn kollect.siem: $REFUSED")
        val refused = logger.single(REFUSED)
        refused.level shouldBe LogLevel.Warn
        refused.text(FORMAT) shouldBe "Cef"
        refused.text("kollect.limit") shouldBe "maximumBytes"
    }

    test("encoding events logs nothing") {
        val logger = RecordingLogger()
        val encoder = encoderTo(logger)
        val response = Payload(ByteArray(0), "application/x-protobuf")
        val ingestion = Ingestion(
            verdict = IngestVerdict.Accepted,
            response = response,
            accepted = 1L,
            rejected = emptyMap(),
        )
        val registry = RegistryEvent.DeclarationRefused(name = "a", refusal = Refusal.Denied)
        val health = HealthEvent.StatusChanged(path = null, from = HealthStatus.Up, to = HealthStatus.Down)
        encoder.encode(format = SiemFormat.Ecs, event = registry, at = AT)
        encoder.encode(format = SiemFormat.Cef, event = health, at = AT)
        encoder.encode(format = SiemFormat.Ecs, ingestion = ingestion, source = Source.of("tenant-a"), at = AT)
        logger.lines.shouldBeEmpty()
    }

    test("label values never reach the log") {
        val logger = RecordingLogger()
        val encoder = encoderTo(logger)
        val labels = Labels(listOf(LabelKey.of("user")), listOf(SECRET_VALUE))
        val snapshot = snapshotOf(gauge(QUEUE_SIZE, labels), colliding(BAD_FAMILY))
        SiemFormat.entries.forEach { format -> encoder.encode(format, snapshot) }
        logger.records.forEach { record -> record.fields.toString() shouldNotContain SECRET_VALUE }
        logger.records.forEach { record -> record.message shouldNotContain SECRET_VALUE }
    }
})
