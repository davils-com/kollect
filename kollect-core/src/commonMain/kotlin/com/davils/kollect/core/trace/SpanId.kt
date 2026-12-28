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

package com.davils.kollect.core.trace

import com.davils.kollect.core.internal.trace.isHexId
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import kotlin.jvm.JvmInline

/**
 * The id of a span within its trace: 16 lower-case hexadecimal digits that are not all zero, as the Trace Context of
 * the W3C and OpenTelemetry define it.
 *
 * @property value the id as text.
 * @since 3.1.0
 */
@JvmInline
public value class SpanId private constructor(public val value: String) {
    /**
     * Returns the id as text.
     *
     * @return [value].
     * @since 3.1.0
     */
    override fun toString(): String = value

    /**
     * Creates span ids.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * The number of digits of a span id: 16.
         *
         * @since 3.1.0
         */
        public const val LENGTH: Int = 16

        /**
         * Returns [text] as a span id.
         *
         * @param text the id.
         * @return the span id.
         * @throws IllegalArgumentException if [text] is no span id; the message shows [text] escaped.
         * @since 3.1.0
         */
        public fun of(text: String): SpanId {
            require(isHexId(text, LENGTH)) {
                "${SafeText.quoted(text)} is no span id of $LENGTH lower-case hexadecimal digits that are not all zero"
            }
            return SpanId(text)
        }

        /**
         * Returns [text] as a span id, or null if it is none.
         *
         * @param text the id, which may come from an attacker.
         * @return the span id, or null.
         * @since 3.1.0
         */
        public fun ofOrNull(text: String): SpanId? {
            val valid = text.takeIf { isHexId(text, LENGTH) }
            return valid?.let(::SpanId)
        }
    }
}
