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

private const val CEF_HEADER_FIELDS: Int = 7
private const val PIPE: Char = '|'
private const val ESCAPE: Char = '\\'
private const val QUOTE: Char = '"'
private const val OPENERS: String = "{["
private const val CLOSERS: String = "}]"
private val CEF_KEY: Regex = Regex("(^| )([A-Za-z0-9_.]+)=")

internal fun cefHeader(line: String): List<String> {
    val ends = unescapedPipes(line).take(CEF_HEADER_FIELDS)
    val starts = listOf(-1) + ends
    return ends.indices.map { index -> line.substring(startIndex = starts[index] + 1, endIndex = ends[index]) }
}

internal fun cefExtension(line: String): String {
    val lastPipe = unescapedPipes(line)[CEF_HEADER_FIELDS - 1]
    return line.substring(startIndex = lastPipe + 1).removeSuffix("\n")
}

private fun unescapedPipes(line: String): List<Int> =
    line.indices.filter { index -> line[index] == PIPE && isUnescaped(line, index) }

private fun isUnescaped(line: String, index: Int): Boolean {
    val slashes = line.substring(startIndex = 0, endIndex = index).takeLastWhile { character -> character == ESCAPE }
    return slashes.length % 2 == 0
}

internal fun cefExtensionKeys(line: String): List<String> {
    val matches = CEF_KEY.findAll(cefExtension(line))
    return matches.map { match -> match.groupValues[2] }.toList()
}

internal fun ecsTopLevelKeys(line: String): List<String> {
    val keys = mutableListOf<String>()
    var depth = 0
    var isInString = false
    var stringStart = 0
    var index = 0
    while (index < line.length) {
        val character = line[index]
        if (isInString && character == ESCAPE) {
            index += 2
            continue
        }
        if (character == QUOTE) {
            val isKey = isInString && depth == 1 && line.getOrNull(index + 1) == ':'
            if (isKey) keys.add(line.substring(startIndex = stringStart + 1, endIndex = index))
            stringStart = index
            isInString = !isInString
        }
        if (!isInString) depth += depthChange(character)
        index++
    }
    return keys
}

private fun depthChange(character: Char): Int =
    OPENERS.count { opener -> opener == character } - CLOSERS.count { closer -> closer == character }
