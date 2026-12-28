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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import com.davils.kore.core.text.SafeText
import kotlin.time.Instant

/**
 * Something that happened at one moment of a span, such as a retry.
 *
 * @property name the name of the event.
 * @property time when it happened.
 * @param attributes the attributes.
 * @property droppedAttributes the attributes left out because they were invalid or beyond the limits.
 * @since 3.1.0
 */
public class SpanEvent @DavilsInternal public constructor(
    public val name: String,
    public val time: Instant,
    attributes: List<Pair<String, String>>,
    public val droppedAttributes: Int,
) {
    /**
     * The attributes, each key once; sensitive values are already redacted.
     *
     * @since 3.1.0
     */
    public val attributes: List<Pair<String, String>> = attributes.immutableList()

    private val fields: List<Any>
        get() = listOf(name, time, attributes, droppedAttributes)

    /**
     * Tells whether [other] is an equal event.
     *
     * @param other the object to compare with.
     * @return true if every part is equal.
     * @since 3.1.0
     */
    override fun equals(other: Any?): Boolean = other is SpanEvent && fields == other.fields

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 3.1.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the event with the number of its attributes, never their values.
     *
     * @return the event as text.
     * @since 3.1.0
     */
    override fun toString(): String = "SpanEvent(${SafeText.quoted(name)}, $time, ${attributes.size} attributes)"
}
