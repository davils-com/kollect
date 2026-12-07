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
import com.davils.kollect.core.Refusal
import com.davils.kollect.core.event.HealthEvent
import com.davils.kollect.core.event.RegistryEvent
import com.davils.kollect.core.fixture.EventRow
import com.davils.kollect.core.fixture.cefExtensionKeys
import com.davils.kollect.core.fixture.cefHeader
import com.davils.kollect.core.fixture.ecsTopLevelKeys
import com.davils.kollect.core.health.HealthStatus
import com.davils.kollect.core.internal.siem.ECS_VERSION
import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.meter.MeasureUnit
import com.davils.kollect.core.meter.MeterKind
import com.davils.kollect.core.meter.Rejection
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.otlp.IngestRejection
import com.davils.kollect.core.otlp.IngestVerdict
import com.davils.kollect.core.otlp.Ingestion
import com.davils.kollect.core.otlp.Source
import com.davils.kollect.core.snapshot.Unreadability
import com.davils.kore.testing.HostileFragments
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Instant

private val AT: Instant = Instant.fromEpochMilliseconds(1_700_000_000_000L)
private val DEVICE: Device = Device(vendor = "Acme", product = "billing", version = "4.2.0")
private val NAME: MetricName = MetricName.of("http.requests")
private val SOURCE: Source = Source.of("tenant-a")
private const val FAMILY: String = "http.requests"
private const val SUCCESS: String = "success"
private const val FAILURE: String = "failure"
private const val DATABASE: String = "db"
private const val HEALTH_ACTION: String = "health-status-changed"
private const val INGESTION_ACTION: String = "ingestion"
private const val LONG_NAME_LENGTH: Int = 100_000
private const val LONG_PAYLOAD_LIMIT: Int = 2_048
private const val SIGNATURE_FIELD: Int = 4
private const val SEVERITY_FIELD: Int = 6
private val SEVERITY: Regex = Regex(""""severity":(\d+)""")
private val ACTION: Regex = Regex(""""action":"([^"]*)"""")
private val OUTCOME: Regex = Regex(""""outcome":"([^"]*)"""")

private val encoder: SiemEncoder = siemEncoder { device = DEVICE }

private val descriptor: Descriptor = Descriptor(
    name = NAME,
    kind = MeterKind.Counter,
    unit = MeasureUnit.SECONDS,
    description = "",
    labelKeys = emptyList(),
)

private fun registryRow(event: RegistryEvent, action: String, severity: Int, outcome: String): EventRow = EventRow(
    action = action,
    severity = severity,
    outcome = outcome,
    encode = { siem, format -> siem.encode(format = format, event = event, at = AT) },
)

private fun healthRow(path: String?, to: HealthStatus, severity: Int, outcome: String): EventRow {
    val event = HealthEvent.StatusChanged(path = path, from = HealthStatus.Degraded, to = to)
    return EventRow(
        action = HEALTH_ACTION,
        severity = severity,
        outcome = outcome,
        encode = { siem, format -> siem.encode(format = format, event = event, at = AT) },
    )
}

private fun ingestionRow(verdict: IngestVerdict, severity: Int, outcome: String): EventRow = EventRow(
    action = INGESTION_ACTION,
    severity = severity,
    outcome = outcome,
    encode = { siem, format ->
        siem.encode(format = format, ingestion = ingestion(verdict), source = SOURCE, at = AT)
    },
)

private fun ingestion(verdict: IngestVerdict, rejected: Map<IngestRejection, Long> = emptyMap()): Ingestion {
    val response = Payload(ByteArray(0), "application/x-protobuf")
    return Ingestion(verdict = verdict, response = response, accepted = 5L, rejected = rejected)
}

private fun refused(name: String): RegistryEvent = RegistryEvent.DeclarationRefused(name, Refusal.Denied)

private val ROWS: List<EventRow> = listOf(
    registryRow(
        event = RegistryEvent.FamilyDeclared(descriptor),
        action = "family-declared",
        severity = 1,
        outcome = SUCCESS,
    ),
    registryRow(
        event = RegistryEvent.FamilyRemoved(NAME),
        action = "family-removed",
        severity = 1,
        outcome = SUCCESS,
    ),
    registryRow(
        event = refused("a"),
        action = "declaration-refused",
        severity = 4,
        outcome = FAILURE,
    ),
    registryRow(
        event = RegistryEvent.FamilyOverflowed(NAME),
        action = "family-overflowed",
        severity = 6,
        outcome = FAILURE,
    ),
    registryRow(
        event = RegistryEvent.FamilyUnreadable(NAME, Unreadability.Stalled),
        action = "family-unreadable",
        severity = 6,
        outcome = FAILURE,
    ),
    registryRow(
        event = RegistryEvent.MeasurementsRejected(Rejection.Negative, 3L),
        action = "measurements-rejected",
        severity = 4,
        outcome = FAILURE,
    ),
    healthRow(path = DATABASE, to = HealthStatus.Up, severity = 1, outcome = SUCCESS),
    healthRow(path = null, to = HealthStatus.Degraded, severity = 5, outcome = FAILURE),
    healthRow(path = DATABASE, to = HealthStatus.Down, severity = 8, outcome = FAILURE),
    ingestionRow(verdict = IngestVerdict.Accepted, severity = 1, outcome = SUCCESS),
    ingestionRow(verdict = IngestVerdict.PartiallyAccepted, severity = 4, outcome = FAILURE),
    ingestionRow(verdict = IngestVerdict.Throttled, severity = 5, outcome = FAILURE),
    ingestionRow(verdict = IngestVerdict.UnsupportedContent, severity = 5, outcome = FAILURE),
    ingestionRow(verdict = IngestVerdict.Malformed, severity = 7, outcome = FAILURE),
    ingestionRow(verdict = IngestVerdict.TooLarge, severity = 7, outcome = FAILURE),
)

private fun textOf(payload: Payload): String = payload.copyBytes().decodeToString()

private fun captured(pattern: Regex, text: String): String? = pattern.find(text)?.let { match -> match.groupValues[1] }

private fun lineOf(format: SiemFormat, event: RegistryEvent): String =
    textOf(encoder.encode(format = format, event = event, at = AT))

class EventEncodingTest : FunSpec({
    test("encodes a family overflow as ECS") {
        val payload = encoder.encode(format = SiemFormat.Ecs, event = RegistryEvent.FamilyOverflowed(NAME), at = AT)
        val expected = listOf(
            """{"@timestamp":"2023-11-14T22:13:20.000Z","ecs":{"version":"$ECS_VERSION"},""",
            """"event":{"kind":"event","dataset":"kollect.registry","action":"family-overflowed",""",
            """"severity":6,"outcome":"failure"},""",
            """"observer":{"vendor":"Acme","product":"billing","version":"4.2.0"},""",
            """"kollect":{"metric":{"name":"$FAMILY"}}}""",
            "\n",
        ).joinToString(separator = "")
        textOf(payload) shouldBe expected
        payload.contentType shouldBe "application/x-ndjson"
    }

    test("encodes a family overflow as CEF") {
        val payload = encoder.encode(format = SiemFormat.Cef, event = RegistryEvent.FamilyOverflowed(NAME), at = AT)
        val expected = "CEF:0|Acme|billing|4.2.0|family-overflowed|Family overflowed|6|rt=1700000000000 " +
            "kollect.metric.name=$FAMILY\n"
        textOf(payload) shouldBe expected
        payload.contentType shouldBe "text/plain; charset=utf-8"
    }

    test("maps every event to its action, severity and outcome") {
        ROWS.forEach { row ->
            val ecs = textOf(row.encode(encoder, SiemFormat.Ecs))
            captured(ACTION, ecs) shouldBe row.action
            captured(SEVERITY, ecs) shouldBe row.severity.toString()
            captured(OUTCOME, ecs) shouldBe row.outcome
            val header = cefHeader(textOf(row.encode(encoder, SiemFormat.Cef)))
            header[SIGNATURE_FIELD] shouldBe row.action
            header[SEVERITY_FIELD] shouldBe row.severity.toString()
        }
    }

    test("writes the source and the rejected counts of an ingestion") {
        val ingestion = ingestion(
            verdict = IngestVerdict.PartiallyAccepted,
            rejected = mapOf(IngestRejection.InvalidLabels to 2L, IngestRejection.OutOfTime to 0L),
        )
        val ecsPayload = encoder.encode(format = SiemFormat.Ecs, ingestion = ingestion, source = SOURCE, at = AT)
        val fields = """"ingestion":{"source":"tenant-a","verdict":"PartiallyAccepted","status_code":200,""" +
            """"accepted":5,"rejected":{"InvalidLabels":2}}"""
        textOf(ecsPayload).contains(fields) shouldBe true
        val cefPayload = encoder.encode(format = SiemFormat.Cef, ingestion = ingestion, source = SOURCE, at = AT)
        val cef = textOf(cefPayload)
        cef.contains("kollect.ingestion.source=tenant-a") shouldBe true
        cef.contains("kollect.ingestion.rejected.InvalidLabels=2") shouldBe true
        cef.contains("OutOfTime") shouldBe false
    }

    test("keeps hostile declaration names inside one field") {
        HostileFragments.all.forEach { fragment ->
            val ecs = lineOf(format = SiemFormat.Ecs, event = refused(fragment))
            val cef = lineOf(format = SiemFormat.Cef, event = refused(fragment))
            listOf(ecs, cef).forEach { line -> line.indexOf('\n') shouldBe line.length - 1 }
            ecsTopLevelKeys(ecs) shouldBe listOf("@timestamp", "ecs", "event", "observer", "kollect")
            cefExtensionKeys(cef) shouldBe listOf("rt", "kollect.declaration.name", "kollect.refusal.kind")
        }
    }

    test("bounds a very long declaration name") {
        val event = refused("x".repeat(LONG_NAME_LENGTH))
        SiemFormat.entries.forEach { format ->
            val size = lineOf(format = format, event = event).encodeToByteArray().size
            (size < LONG_PAYLOAD_LIMIT) shouldBe true
        }
    }

    test("needs a device") {
        shouldThrow<IllegalStateException> { siemEncoder { } }
    }

    test("shows itself") {
        encoder.toString() shouldBe "SiemEncoder(Device(Acme, billing, 4.2.0))"
    }
})
