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

package com.davils.kollect.core.fixture

private const val QUOTE: Char = '"'
private const val ESCAPE: Char = '\\'
private const val HEX_RADIX: Int = 16
private const val UNICODE_DIGITS: Int = 4
private const val NULL_LITERAL: String = "null"
private const val NUMBER_CHARACTERS: String = "+-0123456789.eE"
private val SIMPLE_ESCAPES: Map<Char, String> = mapOf(
    '"' to "\"",
    '\\' to "\\",
    '/' to "/",
    'b' to "\b",
    'f' to "\u000C",
    'n' to "\n",
    'r' to "\r",
    't' to "\t",
)

internal class JsonReader(private val text: String) {
    private var index = 0

    private val readers: Map<Char, () -> Any?> = mapOf(
        '{' to this::readObject,
        '[' to this::readArray,
        QUOTE to this::readString,
        'n' to this::readNull,
    )

    fun readDocument(): Any? {
        val value = readValue()
        check(index == text.length) { "trailing text at $index" }
        return value
    }

    private fun readValue(): Any? {
        val reader = readers[text[index]] ?: this::readNumber
        return reader()
    }

    private fun readObject(): Map<String, Any?> {
        val members = LinkedHashMap<String, Any?>()
        expect('{')
        if (consume('}')) return members
        do {
            val key = readString()
            expect(':')
            check(!members.containsKey(key)) { "duplicate key $key" }
            members[key] = readValue()
        } while (consume(','))
        expect('}')
        return members
    }

    private fun readArray(): List<Any?> {
        val items = mutableListOf<Any?>()
        expect('[')
        if (consume(']')) return items
        do {
            items.add(readValue())
        } while (consume(','))
        expect(']')
        return items
    }

    private fun readString(): String {
        expect(QUOTE)
        val builder = StringBuilder()
        while (text[index] != QUOTE) {
            val character = text[index++]
            if (character == ESCAPE) builder.append(readEscape())
            if (character != ESCAPE) builder.append(character)
        }
        index++
        return builder.toString()
    }

    private fun readEscape(): String {
        val code = text[index++]
        if (code == 'u') return readUnicode()
        return SIMPLE_ESCAPES[code] ?: error("bad escape $code")
    }

    private fun readUnicode(): String {
        val digits = text.substring(startIndex = index, endIndex = index + UNICODE_DIGITS)
        index += UNICODE_DIGITS
        val code = digits.toInt(HEX_RADIX)
        return code.toChar().toString()
    }

    private fun readNumber(): Any {
        val start = index
        while (index < text.length && text[index] in NUMBER_CHARACTERS) index++
        val token = text.substring(startIndex = start, endIndex = index)
        return token.toLongOrNull() ?: token.toDouble()
    }

    private fun readNull(): Any? {
        check(text.startsWith(prefix = NULL_LITERAL, startIndex = index)) { "bad literal at $index" }
        index += NULL_LITERAL.length
        return null
    }

    private fun consume(expected: Char): Boolean {
        val isMatch = index < text.length && text[index] == expected
        if (isMatch) index++
        return isMatch
    }

    private fun expect(expected: Char) {
        check(consume(expected)) { "expected $expected at $index" }
    }
}
