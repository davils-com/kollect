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

package com.davils.kollect.siem.internal

import com.davils.kollect.core.internal.text.Decimals
import com.davils.kollect.siem.Device
import com.davils.kore.core.annotation.DavilsInternal

private const val FIELD_PREFIX: String = "kollect"
private const val LABEL_PREFIX: String = "kollect.label"

internal object CefLine {
    fun of(record: SiemRecord, device: Device): String {
        val header = listOf(
            "CEF:0",
            SiemEscaping.cefHeader(device.vendor),
            SiemEscaping.cefHeader(device.product),
            SiemEscaping.cefHeader(device.version),
            SiemEscaping.cefHeader(record.action),
            SiemEscaping.cefHeader(record.title),
            record.severity.toString(),
        )
        return header.joinToString(separator = "|", postfix = "|") + extension(record) + "\n"
    }

    private fun extension(record: SiemRecord): String {
        val time = "rt=${record.at.toEpochMilliseconds()}"
        val labels = record.labels.map { [key, value] -> pair(key = "$LABEL_PREFIX.${key.value}", value = value) }
        val fields = record.fields.flatMap { field -> flatten(prefix = FIELD_PREFIX, field = field) }
        val parts = buildList {
            add(time)
            addAll(labels)
            addAll(fields)
        }
        return parts.joinToString(separator = " ")
    }

    private fun flatten(prefix: String, field: SiemField): List<String> {
        val path = "$prefix.${field.name}"
        return when (field) {
            is SiemField.Text -> listOf(pair(key = path, value = field.value))
            is SiemField.Whole -> listOf(pair(key = path, value = field.value.toString()))
            is SiemField.Decimal -> listOf(pair(key = path, value = Decimals.text(field.value)))
            is SiemField.DecimalList -> emptyList()
            is SiemField.WholeList -> emptyList()
            is SiemField.Group -> field.fields.flatMap { child -> flatten(prefix = path, field = child) }
        }
    }

    private fun pair(key: String, value: String): String = "$key=${SiemEscaping.cefValue(value)}"
}
