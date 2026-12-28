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

package com.davils.kollect.core.internal.trace

import com.davils.kollect.core.internal.text.TextRules
import com.davils.kollect.core.limit.SpanLimits
import com.davils.kollect.core.name.LabelKey
import com.davils.kollect.core.trace.AttributeRedaction
import com.davils.kollect.core.trace.SpanEvent
import com.davils.kollect.core.trace.SpanRecord
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.text.SafeText
import kotlin.time.Instant

internal class SpanRules(
    val limits: SpanLimits,
    private val redaction: AttributeRedaction,
    private val failures: RecorderFailures,
) {
    fun operationOf(operation: String): String = operation.takeIf(::isName) ?: SpanRecord.INVALID_OPERATION

    fun valueOf(key: String, value: String): String? {
        val name = LabelKey.ofOrNull(key) ?: return null
        val recorded = SafeText.REDACTED.takeIf { isRedacted(name) } ?: value
        return recorded.takeIf { text -> TextRules.isValidText(text, limits.maximumValueLength) }
    }

    fun eventOf(name: String, time: Instant, attributes: Map<String, String>): SpanEvent? {
        if (!isName(name)) return null
        val within = attributes.entries.take(limits.maximumAttributesPerEvent)
        val admitted = within.mapNotNull { [key, value] -> valueOf(key, value)?.let { recorded -> key to recorded } }
        return SpanEvent(
            name = name,
            time = time,
            attributes = admitted,
            droppedAttributes = attributes.size - admitted.size,
        )
    }

    private fun isName(name: String): Boolean =
        name.isNotEmpty() && TextRules.isValidText(name, limits.maximumNameLength)

    private fun isRedacted(key: LabelKey): Boolean {
        val decided = isolated { redaction.redacts(key) }
        return decided.getOrElse { cause ->
            failures.failed(hook = RecorderHook.Redaction, instance = redaction, cause = cause)
            true
        }
    }
}
