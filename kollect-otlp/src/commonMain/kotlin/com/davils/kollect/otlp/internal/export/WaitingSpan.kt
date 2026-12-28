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

package com.davils.kollect.otlp.internal.export

import com.davils.kollect.core.trace.SpanRecord

private const val SPAN_BYTES: Long = 512L
private const val EVENT_BYTES: Long = 128L
private const val ATTRIBUTE_BYTES: Long = 128L
private const val BYTES_PER_CHARACTER: Long = 2L

internal class WaitingSpan(val span: SpanRecord) {
    val bytes: Long = SPAN_BYTES + textBytes(span.operation) + attributeBytes(span.attributes) + eventBytes(span)

    private fun eventBytes(span: SpanRecord): Long = span.events.sumOf { event ->
        EVENT_BYTES + textBytes(event.name) + attributeBytes(event.attributes)
    }

    private fun attributeBytes(attributes: List<Pair<String, String>>): Long = attributes.sumOf { [key, value] ->
        ATTRIBUTE_BYTES + textBytes(key) + textBytes(value)
    }

    private fun textBytes(text: String): Long = text.length * BYTES_PER_CHARACTER
}
