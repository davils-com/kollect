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

package com.davils.kollect.exposition.fixture

import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.record.LogEvent
import com.davils.kore.kheck.record.LogValue

internal data class LoggedRecord(val level: LogLevel, val logger: String, val event: LogEvent) {
    val message: String get() = event.message

    val fields: Map<String, LogValue> get() = event.fields

    val cause: Throwable? get() = event.cause

    val line: String get() = "$level $logger: $message"
}

internal fun LoggedRecord.text(key: String): String? {
    val value = fields[key] as? LogValue.Text
    return value?.value
}

internal fun LoggedRecord.number(key: String): Long? {
    val value = fields[key] as? LogValue.Integer
    return value?.value
}

internal fun LoggedRecord.texts(key: String): List<String> {
    val items = fields[key] as? LogValue.Items ?: return emptyList()
    return items.values.mapNotNull { value -> (value as? LogValue.Text)?.value }
}

internal fun LoggedRecord.counts(key: String): Map<String, Long> {
    val entries = fields[key] as? LogValue.Entries ?: return emptyMap()
    return entries.values.mapValues { (_, value) -> (value as LogValue.Integer).value }
}
