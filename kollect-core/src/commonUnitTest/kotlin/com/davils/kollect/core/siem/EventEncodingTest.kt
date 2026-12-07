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

package com.davils.kollect.core.siem

import com.davils.kollect.core.Payload
import com.davils.kollect.core.Refusal
import com.davils.kollect.core.event.HealthEvent
import com.davils.kollect.core.event.RegistryEvent
import com.davils.kollect.core.fixture.EventRow
import com.davils.kollect.core.fixture.HostileCase
import com.davils.kollect.core.fixture.cefFields
import com.davils.kollect.core.fixture.cefHeader
import com.davils.kollect.core.fixture.jsonKeyPaths
import com.davils.kollect.core.fixture.kollectLeaves
import com.davils.kollect.core.fixture.parseJson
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
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import com.davils.kore.testing.HostileFragments
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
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
private const val REGISTRY_DATASET: String = "kollect.registry"
private const val HEALTH_DATASET: String = "kollect.health"
private const val INGESTION_DATASET: String = "kollect.ingestion"
private const val HEALTH_TITLE: String = "Health status changed"
private const val INGESTION_TITLE: String = "OTLP ingestion"
private const val LONG_NAME_LENGTH: Int = 100_000
private const val LONG_PAYLOAD_LIMIT: Int = 2_048
private const val CUT_MARKER: String = "…(+99744 chars)"
private const val SIGNATURE_FIELD: Int = 4
private const val NAME_FIELD: Int = 5
private const val SEVERITY_FIELD: Int = 6
private val SEVERITY: Regex = Regex(""""severity":(\d+)""")
private val ACTION: Regex = Regex(""""action":"([^"]*)"""")
private val OUTCOME: Regex = Regex(""""outcome":"([^"]*)"""")
private val DATASET: Regex = Regex(""""dataset":"([^"]*)"""")

private val encoder: SiemEncoder = siemEncoder { device = DEVICE }

private val ECS_COMMON_PATHS: List<String> = listOf(
    "@timestamp",
    "ecs",
    "ecs.version",
    "event",
    "event.kind",
    "event.dataset",
    "event.action",
    "event.severity",
    "event.outcome",
    "observer",
    "observer.vendor",
    "observer.product",
    "observer.version",
    "kollect",
)
private const val DECLARATION_NAME: String = "kollect.declaration.name"
private const val REFUSAL_KIND: String = "kollect.refusal.kind"
private const val REFUSAL_DETAIL: String = "kollect.refusal.detail"
private const val HEALTH_MEMBER: String = "kollect.health.member"
private const val HEALTH_FROM: String = "kollect.health.from"
private const val HEALTH_TO: String = "kollect.health.to"
private const val METRIC_NAME: String = "kollect.metric.name"
private const val METRIC_KIND: String = "kollect.metric.kind"
private const val BAD_NAME: String = "bad name"
private const val SERIES: String = "series"

private fun descriptorOf(unit: MeasureUnit): Descriptor = Descriptor(
    name = NAME,
    kind = MeterKind.Counter,
    unit = unit,
    description = "",
    labelKeys = emptyList(),
)

private val descriptor: Descriptor = descriptorOf(MeasureUnit.SECONDS)

private fun detailOf(refusal: Refusal): RegistryEvent = RegistryEvent.DeclarationRefused(name = "a", refusal = refusal)

private fun statusChanged(path: String?, to: HealthStatus): HealthEvent =
    HealthEvent.StatusChanged(path = path, from = HealthStatus.Degraded, to = to)

private val HOSTILE_CASES: List<HostileCase> = listOf(
    HostileCase(
        leaf = DECLARATION_NAME,
        leaves = listOf(DECLARATION_NAME, REFUSAL_KIND),
        encode = { siem, format, text -> siem.encode(format = format, event = refused(text), at = AT) },
    ),
    HostileCase(
        leaf = REFUSAL_DETAIL,
        leaves = listOf(DECLARATION_NAME, REFUSAL_KIND, REFUSAL_DETAIL),
        encode = { siem, format, text ->
            siem.encode(format = format, event = detailOf(Refusal.Invalid(text)), at = AT)
        },
    ),
    HostileCase(
        leaf = REFUSAL_DETAIL,
        leaves = listOf(DECLARATION_NAME, REFUSAL_KIND, REFUSAL_DETAIL),
        encode = { siem, format, text ->
            siem.encode(format = format, event = detailOf(Refusal.LimitReached(text)), at = AT)
        },
    ),
    HostileCase(
        leaf = HEALTH_MEMBER,
        leaves = listOf(HEALTH_MEMBER, HEALTH_FROM, HEALTH_TO),
        encode = { siem, format, text ->
            siem.encode(format = format, event = statusChanged(text, HealthStatus.Down), at = AT)
        },
    ),
)

private val REFUSALS: List<Triple<Refusal, String, String?>> = listOf(
    Triple(first = Refusal.Invalid(BAD_NAME), second = "Invalid", third = BAD_NAME),
    Triple(first = Refusal.Conflict(descriptor), second = "Conflict", third = FAMILY),
    Triple(first = Refusal.LimitReached(SERIES), second = "LimitReached", third = SERIES),
    Triple(first = Refusal.Denied, second = "Denied", third = null),
    Triple(first = Refusal.FilterFailed, second = "FilterFailed", third = null),
    Triple(first = Refusal.Closed, second = "Closed", third = null),
)

private fun refusalLeavesOf(row: Triple<Refusal, String, String?>): Map<String, String> {
    val detail = row.third?.let { value -> REFUSAL_DETAIL to value }
    return listOfNotNull(REFUSAL_KIND to row.second, detail).toMap()
}

private fun registryRow(
    event: RegistryEvent,
    action: String,
    title: String,
    severity: Int,
    outcome: String,
): EventRow = EventRow(
    dataset = REGISTRY_DATASET,
    action = action,
    title = title,
    severity = severity,
    outcome = outcome,
    encode = { siem, format -> siem.encode(format = format, event = event, at = AT) },
)

private fun healthRow(path: String?, to: HealthStatus, severity: Int, outcome: String): EventRow {
    val event = HealthEvent.StatusChanged(path = path, from = HealthStatus.Degraded, to = to)
    return EventRow(
        dataset = HEALTH_DATASET,
        action = HEALTH_ACTION,
        title = HEALTH_TITLE,
        severity = severity,
        outcome = outcome,
        encode = { siem, format -> siem.encode(format = format, event = event, at = AT) },
    )
}

private fun ingestionRow(verdict: IngestVerdict, severity: Int, outcome: String): EventRow = EventRow(
    dataset = INGESTION_DATASET,
    action = INGESTION_ACTION,
    title = INGESTION_TITLE,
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
        title = "Family declared",
        severity = 1,
        outcome = SUCCESS,
    ),
    registryRow(
        event = RegistryEvent.FamilyRemoved(NAME),
        action = "family-removed",
        title = "Family removed",
        severity = 1,
        outcome = SUCCESS,
    ),
    registryRow(
        event = refused("a"),
        action = "declaration-refused",
        title = "Declaration refused",
        severity = 4,
        outcome = FAILURE,
    ),
    registryRow(
        event = RegistryEvent.FamilyOverflowed(NAME),
        action = "family-overflowed",
        title = "Family overflowed",
        severity = 6,
        outcome = FAILURE,
    ),
    registryRow(
        event = RegistryEvent.FamilyUnreadable(NAME, Unreadability.Stalled),
        action = "family-unreadable",
        title = "Family unreadable",
        severity = 6,
        outcome = FAILURE,
    ),
    registryRow(
        event = RegistryEvent.MeasurementsRejected(Rejection.Negative, 3L),
        action = "measurements-rejected",
        title = "Measurements rejected",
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

private fun leavesOf(format: SiemFormat, payload: Payload): Map<String, String> =
    kollectLeaves(format = format, line = textOf(payload))

private fun checkHostile(case: HostileCase, format: SiemFormat, fragment: String) {
    val line = textOf(case.encode(encoder, format, fragment))
    line.indexOf('\n') shouldBe line.length - 1
    val leaves = kollectLeaves(format = format, line = line)
    leaves[case.leaf] shouldBe SafeText.text(fragment)
    leaves.keys.toList() shouldBe case.leaves
    when (format) {
        SiemFormat.Ecs -> jsonKeyPaths(parseJson(line.removeSuffix("\n"))) shouldBe
            ECS_COMMON_PATHS + groupedPaths(case.leaves)

        SiemFormat.Cef -> cefFields(line).keys.toList() shouldBe listOf("rt") + case.leaves
    }
}

private fun groupedPaths(leaves: List<String>): List<String> =
    leaves.flatMap { leaf -> listOf(leaf.substringBeforeLast('.'), leaf) }.distinct()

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

    test("maps every event to its dataset, action, name, severity and outcome") {
        ROWS.forEach { row ->
            val ecs = textOf(row.encode(encoder, SiemFormat.Ecs))
            captured(DATASET, ecs) shouldBe row.dataset
            captured(ACTION, ecs) shouldBe row.action
            captured(SEVERITY, ecs) shouldBe row.severity.toString()
            captured(OUTCOME, ecs) shouldBe row.outcome
            val header = cefHeader(textOf(row.encode(encoder, SiemFormat.Cef)))
            header[SIGNATURE_FIELD] shouldBe row.action
            header[NAME_FIELD] shouldBe row.title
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

    test("round-trips hostile text of every caller-text field through both formats") {
        HostileFragments.all.forEach { fragment ->
            HOSTILE_CASES.forEach { case ->
                SiemFormat.entries.forEach { format -> checkHostile(case = case, format = format, fragment = fragment) }
            }
        }
    }

    test("writes the kind and the detail of every refusal") {
        REFUSALS.forEach { row ->
            val expected = refusalLeavesOf(row)
            SiemFormat.entries.forEach { format ->
                val payload = encoder.encode(format = format, event = detailOf(row.first), at = AT)
                val leaves = leavesOf(format = format, payload = payload)
                leaves.filterKeys { key -> key.startsWith("kollect.refusal.") } shouldBe expected
            }
        }
    }

    test("names the member of a health change, or the registry without a path") {
        val member = mapOf(HEALTH_MEMBER to DATABASE, HEALTH_FROM to "Degraded", HEALTH_TO to "Up")
        val registry = mapOf(HEALTH_MEMBER to "registry", HEALTH_FROM to "Degraded", HEALTH_TO to "Down")
        SiemFormat.entries.forEach { format ->
            val named = encoder.encode(format = format, event = statusChanged(DATABASE, HealthStatus.Up), at = AT)
            leavesOf(format = format, payload = named) shouldBe member
            val unnamed = encoder.encode(format = format, event = statusChanged(null, HealthStatus.Down), at = AT)
            leavesOf(format = format, payload = unnamed) shouldBe registry
        }
    }

    test("leaves the unit out of a declared family without one") {
        val withUnit = mapOf(METRIC_NAME to FAMILY, METRIC_KIND to "Counter", "kollect.metric.unit" to "s")
        val withoutUnit = mapOf(METRIC_NAME to FAMILY, METRIC_KIND to "Counter")
        SiemFormat.entries.forEach { format ->
            val seconds = RegistryEvent.FamilyDeclared(descriptorOf(MeasureUnit.SECONDS))
            val none = RegistryEvent.FamilyDeclared(descriptorOf(MeasureUnit.NONE))
            leavesOf(format, encoder.encode(format = format, event = seconds, at = AT)) shouldBe withUnit
            leavesOf(format, encoder.encode(format = format, event = none, at = AT)) shouldBe withoutUnit
        }
    }

    test("writes why a family is unreadable and which measurements were rejected") {
        val unreadable = RegistryEvent.FamilyUnreadable(NAME, Unreadability.Stalled)
        val rejected = RegistryEvent.MeasurementsRejected(Rejection.Negative, 3L)
        SiemFormat.entries.forEach { format ->
            val unreadablePayload = encoder.encode(format = format, event = unreadable, at = AT)
            leavesOf(format, unreadablePayload) shouldBe
                mapOf(METRIC_NAME to FAMILY, "kollect.metric.unreadability" to "Stalled")
            val rejectedPayload = encoder.encode(format = format, event = rejected, at = AT)
            leavesOf(format, rejectedPayload) shouldBe
                mapOf("kollect.rejection.reason" to "Negative", "kollect.rejection.count" to "3")
        }
    }

    test("bounds a very long declaration name and marks the cut") {
        val longName = "x".repeat(LONG_NAME_LENGTH)
        val event = refused(longName)
        SiemFormat.entries.forEach { format ->
            val line = lineOf(format = format, event = event)
            (line.encodeToByteArray().size < LONG_PAYLOAD_LIMIT) shouldBe true
            val written = kollectLeaves(format = format, line = line)[DECLARATION_NAME].orEmpty()
            written shouldBe SafeText.text(longName)
            written shouldEndWith CUT_MARKER
        }
    }

    test("needs a device") {
        shouldThrow<IllegalStateException> { siemEncoder { } }
    }

    test("shows itself") {
        encoder.toString() shouldBe "SiemEncoder(Device(Acme, billing, 4.2.0))"
    }
})
