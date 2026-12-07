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

import com.davils.kollect.core.name.LabelKey

private const val FIRST_PRINTABLE: Char = ' '
private const val DELETE: Char = '\u007F'
private const val LINE_SEPARATOR: Char = '\u2028'
private const val PARAGRAPH_SEPARATOR: Char = '\u2029'
private const val HEX_RADIX: Int = 16
private const val UNICODE_DIGITS: Int = 4
private const val PAIR_WIDTH: Int = 2

private val JSON_ESCAPES: Map<Char, String> = mapOf(
    '"' to "\\\"",
    '\\' to "\\\\",
    '\b' to "\\b",
    '\u000C' to "\\f",
    '\n' to "\\n",
    '\r' to "\\r",
    '\t' to "\\t",
)
private val CEF_HEADER_ESCAPES: Map<Char, String> = mapOf('\\' to "\\\\", '|' to "\\|")
private val CEF_VALUE_ESCAPES: Map<Char, String> = mapOf('\\' to "\\\\", '=' to "\\=", '\n' to "\\n", '\r' to "\\r")

internal object SiemEscaping {
    fun jsonString(text: String): String = buildString(text.length + 2) {
        append('"')
        var index = 0
        while (index < text.length) {
            val character = text[index]
            val isPair = startsSurrogatePair(text = text, index = index)
            if (isPair) append(character).append(text[index + 1])
            if (!isPair) append(jsonCharacter(character))
            index += PAIR_WIDTH.takeIf { isPair } ?: 1
        }
        append('"')
    }

    fun cefHeader(text: String): String = escaped(text = text, escapes = CEF_HEADER_ESCAPES)

    fun cefValue(text: String): String = escaped(text = text, escapes = CEF_VALUE_ESCAPES)

    fun ecsLabelKey(key: LabelKey): String = key.value.replace(oldChar = '.', newChar = '_')

    private fun startsSurrogatePair(text: String, index: Int): Boolean =
        text[index].isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()

    private fun jsonCharacter(character: Char): String {
        val escape = JSON_ESCAPES[character]
        val hasUnicodeEscape = needsUnicodeEscape(character)
        return escape ?: unicodeEscape(character).takeIf { hasUnicodeEscape } ?: character.toString()
    }

    private fun needsUnicodeEscape(character: Char): Boolean = character < FIRST_PRINTABLE ||
        character == DELETE ||
        character == LINE_SEPARATOR ||
        character == PARAGRAPH_SEPARATOR ||
        character.isSurrogate()

    private fun unicodeEscape(character: Char): String {
        val digits = character.code.toString(HEX_RADIX).padStart(UNICODE_DIGITS, '0')
        return "\\u$digits"
    }

    private fun escaped(text: String, escapes: Map<Char, String>): String = buildString(text.length) {
        text.forEach { character ->
            val escape = escapes[character]
            if (escape != null) append(escape)
            if (escape == null) append(character)
        }
    }
}
