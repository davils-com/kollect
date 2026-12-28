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

package com.davils.kollect.core.internal.trace

import com.davils.kollect.core.trace.SpanContext
import com.davils.kollect.core.trace.SpanId
import com.davils.kollect.core.trace.TraceId

internal object Traceparent {
    private const val VERSION: String = "00"
    private const val INVALID_VERSION: String = "ff"
    private const val SAMPLED: String = "01"
    private const val UNSAMPLED: String = "00"
    private const val SEPARATOR: Char = '-'
    private const val LENGTH: Int = 55
    private const val HEX_RADIX: Int = 16
    private const val SAMPLED_BIT: Int = 1

    private val versionRange: IntRange = 0..1
    private val traceRange: IntRange = 3..34
    private val spanRange: IntRange = 36..51
    private val flagsRange: IntRange = 53..54
    private val separators: List<Int> = listOf(2, 35, 52)

    fun textOf(context: SpanContext): String {
        val flags = SAMPLED.takeIf { context.isSampled } ?: UNSAMPLED
        return "$VERSION$SEPARATOR${context.traceId}$SEPARATOR${context.spanId}$SEPARATOR$flags"
    }

    fun contextOf(text: String): SpanContext? {
        val isValid = isFramed(text) && isFilled(text)
        if (!isValid) return null
        return SpanContext(
            traceId = TraceId.of(text.substring(traceRange)),
            spanId = SpanId.of(text.substring(spanRange)),
            isSampled = text[flagsRange.last].digitToInt(HEX_RADIX) and SAMPLED_BIT != 0,
            isRemote = true,
        )
    }

    private fun isFramed(text: String): Boolean {
        if (text.length < LENGTH) return false
        val isEnded = text.length == LENGTH || isExtended(text)
        return isEnded && separators.all { index -> text[index] == SEPARATOR }
    }

    private fun isExtended(text: String): Boolean = !text.startsWith(VERSION) && text[LENGTH] == SEPARATOR

    private fun isFilled(text: String): Boolean {
        val version = text.substring(versionRange)
        val isVersionValid = isHex(version) && version != INVALID_VERSION
        val isTraceValid = isHexId(text.substring(traceRange), TraceId.LENGTH)
        val isSpanValid = isHexId(text.substring(spanRange), SpanId.LENGTH)
        return isVersionValid && isTraceValid && isSpanValid && isHex(text.substring(flagsRange))
    }
}
