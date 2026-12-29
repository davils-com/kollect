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

package com.davils.kollect.siem.internal

import com.davils.kollect.core.Refusal
import com.davils.kollect.core.event.HealthEvent
import com.davils.kollect.core.event.RegistryEvent
import com.davils.kollect.core.health.HealthStatus
import com.davils.kollect.otlp.IngestRejection
import com.davils.kollect.otlp.IngestVerdict
import com.davils.kollect.otlp.Ingestion
import com.davils.kollect.otlp.Source
import kotlin.time.Instant

private const val REGISTRY: String = "kollect.registry"
private const val HEALTH: String = "kollect.health"
private const val INGESTION: String = "kollect.ingestion"
private const val SUCCESS: String = "success"
private const val FAILURE: String = "failure"
private const val NAME: String = "name"
private const val KIND: String = "kind"
private const val METRIC: String = "metric"
private const val REGISTRY_MEMBER: String = "registry"
private const val INFORMATIONAL: Int = 1
private const val NOTICE: Int = 4
private const val WARNING: Int = 5
private const val ERROR: Int = 6
private const val CRITICAL: Int = 7
private const val ALERT: Int = 8

internal object EventRecords {
    fun of(event: RegistryEvent, at: Instant): SiemRecord = when (event) {
        is RegistryEvent.FamilyDeclared -> {
            registry(
                at = at,
                action = "family-declared",
                title = "Family declared",
                severity = INFORMATIONAL,
                isSuccess = true,
                fields = listOf(declaredMetric(event)),
            )
        }

        is RegistryEvent.FamilyRemoved -> {
            registry(
                at = at,
                action = "family-removed",
                title = "Family removed",
                severity = INFORMATIONAL,
                isSuccess = true,
                fields = listOf(metric(name = event.name.value)),
            )
        }

        is RegistryEvent.DeclarationRefused -> {
            refused(event, at)
        }

        is RegistryEvent.FamilyOverflowed -> {
            registry(
                at = at,
                action = "family-overflowed",
                title = "Family overflowed",
                severity = ERROR,
                isSuccess = false,
                fields = listOf(metric(name = event.name.value)),
            )
        }

        is RegistryEvent.FamilyUnreadable -> {
            registry(
                at = at,
                action = "family-unreadable",
                title = "Family unreadable",
                severity = ERROR,
                isSuccess = false,
                fields = listOf(unreadableMetric(event)),
            )
        }

        is RegistryEvent.MeasurementsRejected -> {
            rejected(event, at)
        }
    }

    fun of(event: HealthEvent, at: Instant): SiemRecord = when (event) {
        is HealthEvent.StatusChanged -> {
            record(
                at = at,
                dataset = HEALTH,
                action = "health-status-changed",
                title = "Health status changed",
                severity = severityOf(event.to),
                isSuccess = event.to == HealthStatus.Up,
                fields = listOf(health(event)),
            )
        }
    }

    fun of(ingestion: Ingestion, source: Source, at: Instant): SiemRecord = record(
        at = at,
        dataset = INGESTION,
        action = "ingestion",
        title = "OTLP ingestion",
        severity = severityOf(ingestion.verdict),
        isSuccess = ingestion.verdict == IngestVerdict.Accepted,
        fields = listOf(ingestionGroup(ingestion, source)),
    )

    private fun refused(event: RegistryEvent.DeclarationRefused, at: Instant): SiemRecord = registry(
        at = at,
        action = "declaration-refused",
        title = "Declaration refused",
        severity = NOTICE,
        isSuccess = false,
        fields = listOf(declaration(event), refusal(event.refusal)),
    )

    private fun rejected(event: RegistryEvent.MeasurementsRejected, at: Instant): SiemRecord = registry(
        at = at,
        action = "measurements-rejected",
        title = "Measurements rejected",
        severity = NOTICE,
        isSuccess = false,
        fields = listOf(rejection(event)),
    )

    private fun registry(
        at: Instant,
        action: String,
        title: String,
        severity: Int,
        isSuccess: Boolean,
        fields: List<SiemField>,
    ): SiemRecord = record(
        at = at,
        dataset = REGISTRY,
        action = action,
        title = title,
        severity = severity,
        isSuccess = isSuccess,
        fields = fields,
    )

    private fun record(
        at: Instant,
        dataset: String,
        action: String,
        title: String,
        severity: Int,
        isSuccess: Boolean,
        fields: List<SiemField>,
    ): SiemRecord = SiemRecord(
        at = at,
        kind = RecordKind.Event,
        dataset = dataset,
        action = action,
        title = title,
        severity = severity,
        outcome = outcomeOf(isSuccess),
        labels = emptyList(),
        fields = fields,
    )

    private fun outcomeOf(isSuccess: Boolean): String = when (isSuccess) {
        true -> SUCCESS
        false -> FAILURE
    }

    private fun text(name: String, value: String): SiemField = SiemField.Text(name = name, value = value)

    private fun whole(name: String, value: Long): SiemField = SiemField.Whole(name = name, value = value)

    private fun group(name: String, fields: List<SiemField>): SiemField = SiemField.Group(name = name, fields = fields)

    private fun metric(name: String, more: List<SiemField> = emptyList()): SiemField =
        group(name = METRIC, fields = listOf(text(name = NAME, value = name)) + more)

    private fun unreadableMetric(event: RegistryEvent.FamilyUnreadable): SiemField =
        metric(name = event.name.value, more = listOf(text(name = "unreadability", value = event.reason.name)))

    private fun declaredMetric(event: RegistryEvent.FamilyDeclared): SiemField {
        val descriptor = event.descriptor
        val unit = descriptor.unit.ucum
        val unitField = text(name = "unit", value = unit).takeIf { unit.isNotEmpty() }
        val kindField = text(name = KIND, value = descriptor.kind.name)
        return metric(name = descriptor.name.value, more = listOfNotNull(kindField, unitField))
    }

    private fun declaration(event: RegistryEvent.DeclarationRefused): SiemField =
        group(name = "declaration", fields = listOf(text(name = NAME, value = EventText.of(event.name))))

    private fun refusal(refusal: Refusal): SiemField {
        val kind = text(name = KIND, value = refusalKind(refusal))
        val detail = refusalDetail(refusal)?.let { value -> text(name = "detail", value = value) }
        return group(name = "refusal", fields = listOfNotNull(kind, detail))
    }

    private fun refusalKind(refusal: Refusal): String = when (refusal) {
        is Refusal.Invalid -> "Invalid"
        is Refusal.Conflict -> "Conflict"
        is Refusal.LimitReached -> "LimitReached"
        Refusal.Denied -> "Denied"
        Refusal.FilterFailed -> "FilterFailed"
        Refusal.Closed -> "Closed"
    }

    private fun refusalDetail(refusal: Refusal): String? = when (refusal) {
        is Refusal.Invalid -> EventText.of(refusal.problem)
        is Refusal.Conflict -> refusal.existing.name.value
        is Refusal.LimitReached -> EventText.of(refusal.limit)
        Refusal.Denied -> null
        Refusal.FilterFailed -> null
        Refusal.Closed -> null
    }

    private fun rejection(event: RegistryEvent.MeasurementsRejected): SiemField = group(
        name = "rejection",
        fields = listOf(
            text(name = "reason", value = event.rejection.name),
            whole(name = "count", value = event.count),
        ),
    )

    private fun health(event: HealthEvent.StatusChanged): SiemField {
        val member = event.path?.let { path -> EventText.of(path) } ?: REGISTRY_MEMBER
        return group(
            name = "health",
            fields = listOf(
                text(name = "member", value = member),
                text(name = "from", value = event.from.name),
                text(name = "to", value = event.to.name),
            ),
        )
    }

    private fun severityOf(status: HealthStatus): Int = when (status) {
        HealthStatus.Up -> INFORMATIONAL
        HealthStatus.Degraded -> WARNING
        HealthStatus.Down -> ALERT
    }

    private fun severityOf(verdict: IngestVerdict): Int = when (verdict) {
        IngestVerdict.Accepted -> INFORMATIONAL
        IngestVerdict.PartiallyAccepted -> NOTICE
        IngestVerdict.Throttled -> WARNING
        IngestVerdict.UnsupportedContent -> WARNING
        IngestVerdict.Malformed -> CRITICAL
        IngestVerdict.TooLarge -> CRITICAL
    }

    private fun ingestionGroup(ingestion: Ingestion, source: Source): SiemField {
        val rejected = IngestRejection.entries.mapNotNull { reason -> countedRejection(ingestion, reason) }
        val rejectedGroup = group(name = "rejected", fields = rejected).takeIf { rejected.isNotEmpty() }
        val fields = listOf(
            text(name = "source", value = source.id),
            text(name = "verdict", value = ingestion.verdict.name),
            whole(name = "status_code", value = ingestion.verdict.statusCode.toLong()),
            whole(name = "accepted", value = ingestion.accepted),
        )
        return group(name = "ingestion", fields = fields + listOfNotNull(rejectedGroup))
    }

    private fun countedRejection(ingestion: Ingestion, reason: IngestRejection): SiemField? {
        val count = ingestion.rejected[reason] ?: 0L
        return whole(name = reason.name, value = count).takeIf { count > 0L }
    }
}
