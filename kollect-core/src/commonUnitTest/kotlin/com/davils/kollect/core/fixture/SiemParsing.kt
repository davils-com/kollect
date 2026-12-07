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

import com.davils.kollect.core.siem.SiemFormat

private const val CEF_HEADER_FIELDS: Int = 7
private const val PIPE: Char = '|'
private const val EQUALS: Char = '='
private const val ESCAPE: Char = '\\'
private const val KOLLECT: String = "kollect"
private const val NULL_TEXT: String = "null"
private val CEF_ESCAPE: Regex = Regex("""\\(.)""")
private val CEF_DECODED: Map<String, String> = mapOf("\\" to "\\", "=" to "=", "n" to "\n", "r" to "\r")

internal fun parseJson(line: String): Any? = JsonReader(line).readDocument()

internal fun jsonValue(document: Any?, path: String): Any? =
    path.split('.').fold(document) { node, key -> (checkNotNull(node) as Map<*, *>)[key] }

internal fun jsonKeyPaths(value: Any?, prefix: String = ""): List<String> {
    if (value !is Map<*, *>) return emptyList()
    return value.entries.flatMap { entry ->
        val path = "$prefix${keyOf(checkNotNull(entry.key))}"
        listOf(path) + jsonKeyPaths(value = entry.value, prefix = "$path.")
    }
}

internal fun cefHeader(line: String): List<String> {
    val ends = unescapedIndices(text = line, target = PIPE).take(CEF_HEADER_FIELDS)
    val starts = listOf(-1) + ends
    return ends.indices.map { index -> line.substring(startIndex = starts[index] + 1, endIndex = ends[index]) }
}

internal fun cefFields(line: String): Map<String, String> {
    val extension = cefExtension(line)
    val equals = unescapedIndices(text = extension, target = EQUALS)
    val keyStarts = equals.map { position -> extension.lastIndexOf(char = ' ', startIndex = position) + 1 }
    val fields = LinkedHashMap<String, String>()
    equals.indices.forEach { index ->
        val nextStart = keyStarts.getOrNull(index + 1)
        val valueEnd = nextStart?.let { start -> start - 1 } ?: extension.length
        val key = extension.substring(startIndex = keyStarts[index], endIndex = equals[index])
        val raw = extension.substring(startIndex = equals[index] + 1, endIndex = valueEnd)
        check(fields.put(key, decodeCef(raw)) == null) { "duplicate key $key" }
    }
    return fields
}

internal fun kollectLeaves(format: SiemFormat, line: String): Map<String, String> = when (format) {
    SiemFormat.Ecs -> ecsLeaves(line)
    SiemFormat.Cef -> cefFields(line).filterKeys { key -> key.startsWith("$KOLLECT.") }
}

private fun ecsLeaves(line: String): Map<String, String> {
    val document = parseJson(line.removeSuffix("\n"))
    return flatten(prefix = KOLLECT, value = jsonValue(document = document, path = KOLLECT))
}

private fun cefExtension(line: String): String {
    val lastPipe = unescapedIndices(text = line, target = PIPE)[CEF_HEADER_FIELDS - 1]
    return line.substring(startIndex = lastPipe + 1).removeSuffix("\n")
}

private fun decodeCef(raw: String): String =
    CEF_ESCAPE.replace(raw) { match -> CEF_DECODED.getValue(match.groupValues[1]) }

private fun flatten(prefix: String, value: Any?): Map<String, String> {
    if (value !is Map<*, *>) return mapOf(prefix to (value?.toString() ?: NULL_TEXT))
    return value.entries.fold(emptyMap()) { leaves, entry ->
        leaves + flatten(prefix = "$prefix.${keyOf(checkNotNull(entry.key))}", value = entry.value)
    }
}

private fun unescapedIndices(text: String, target: Char): List<Int> =
    text.indices.filter { index -> text[index] == target && isUnescaped(text, index) }

private fun isUnescaped(text: String, index: Int): Boolean {
    val slashes = text.substring(startIndex = 0, endIndex = index).takeLastWhile { character -> character == ESCAPE }
    return slashes.length % 2 == 0
}

private fun keyOf(key: Any): String = key.toString()
