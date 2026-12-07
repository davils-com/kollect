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

package com.davils.kollect.core.internal.siem

import com.davils.kollect.core.internal.text.Decimals
import com.davils.kollect.core.siem.Device
import kotlin.time.Instant

private const val JSON_NULL: String = "null"

internal object EcsLine {
    fun of(record: SiemRecord, device: Device): String {
        val members = listOfNotNull(
            member(key = "@timestamp", value = text(timestamp(record.at))),
            member(key = "ecs", value = objectOf(listOf(member(key = "version", value = text(ECS_VERSION))))),
            member(key = "event", value = objectOf(eventMembers(record))),
            member(key = "observer", value = objectOf(observerMembers(device))),
            labelsMember(record),
            member(key = "kollect", value = objectOf(record.fields.map(::fieldMember))),
        )
        return objectOf(members) + "\n"
    }

    private fun timestamp(at: Instant): String = Instant.fromEpochMilliseconds(at.toEpochMilliseconds()).toString()

    private fun eventMembers(record: SiemRecord): List<String> {
        val kind = member(key = "kind", value = text(record.kind.name.lowercase()))
        val dataset = member(key = "dataset", value = text(record.dataset))
        if (record.kind == RecordKind.Metric) return listOf(kind, dataset)
        val action = member(key = "action", value = text(record.action))
        val severity = member(key = "severity", value = record.severity.toString())
        val outcome = record.outcome?.let { member(key = "outcome", value = text(it)) }
        return listOfNotNull(kind, dataset, action, severity, outcome)
    }

    private fun observerMembers(device: Device): List<String> = listOf(
        member(key = "vendor", value = text(device.vendor)),
        member(key = "product", value = text(device.product)),
        member(key = "version", value = text(device.version)),
    )

    private fun labelsMember(record: SiemRecord): String? {
        if (record.labels.isEmpty()) return null
        val members = record.labels.map { (key, value) ->
            member(key = SiemEscaping.ecsLabelKey(key), value = text(value))
        }
        return member(key = "labels", value = objectOf(members))
    }

    private fun fieldMember(field: SiemField): String = member(key = field.name, value = valueOf(field))

    private fun valueOf(field: SiemField): String = when (field) {
        is SiemField.Text -> text(field.value)
        is SiemField.Whole -> field.value.toString()
        is SiemField.Decimal -> number(field.value)
        is SiemField.DecimalList -> arrayOf(field.values.map(::number))
        is SiemField.WholeList -> arrayOf(field.values.map(Long::toString))
        is SiemField.Group -> objectOf(field.fields.map(::fieldMember))
    }

    private fun number(value: Double): String = Decimals.text(value).takeIf { value.isFinite() } ?: JSON_NULL

    private fun arrayOf(items: List<String>): String = items.joinToString(separator = ",", prefix = "[", postfix = "]")

    private fun objectOf(members: List<String>): String =
        members.joinToString(separator = ",", prefix = "{", postfix = "}")

    private fun member(key: String, value: String): String = "${text(key)}:$value"

    private fun text(value: String): String = SiemEscaping.jsonString(value)
}
