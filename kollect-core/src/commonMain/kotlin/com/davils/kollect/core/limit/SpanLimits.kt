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

package com.davils.kollect.core.limit

import com.davils.kollect.core.internal.limit.Bound
import com.davils.kollect.core.internal.limit.boundedAll
import com.davils.kollect.core.internal.limit.hashOfBounds
import com.davils.kollect.core.internal.limit.sameBounds
import com.davils.kollect.core.internal.limit.showBounds
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.validateOrThrow

private const val SUBJECT: String = "span limits"

/**
 * The limits that bound one recorded span: how many attributes and events it holds and how long its texts are.
 *
 * What exceeds a limit is left out and counted in the span, never cut. Every limit is at least 1 and none exceeds its
 * hard ceiling.
 *
 * @since 3.1.0
 */
public class SpanLimits internal constructor(builder: SpanLimitsBuilder) : Validatable {
    /**
     * The most attributes of a span: 64 by default, at most [HARD_ATTRIBUTES].
     *
     * @since 3.1.0
     */
    public val maximumAttributes: Int = builder.maximumAttributes

    /**
     * The most events of a span: 32 by default, at most [HARD_EVENTS].
     *
     * @since 3.1.0
     */
    public val maximumEvents: Int = builder.maximumEvents

    /**
     * The most attributes of an event: 16 by default, at most [HARD_ATTRIBUTES_PER_EVENT].
     *
     * @since 3.1.0
     */
    public val maximumAttributesPerEvent: Int = builder.maximumAttributesPerEvent

    /**
     * The most characters of the name of an operation or an event: 128 by default, at most [HARD_NAME_LENGTH].
     *
     * @since 3.1.0
     */
    public val maximumNameLength: Int = builder.maximumNameLength

    /**
     * The most characters of the value of an attribute: 256 by default, at most [HARD_VALUE_LENGTH].
     *
     * @since 3.1.0
     */
    public val maximumValueLength: Int = builder.maximumValueLength

    init {
        validateOrThrow(SUBJECT)
    }

    private val counts: List<Bound>
        get() = listOf(
            Bound(property = ::maximumAttributes, value = maximumAttributes, ceiling = HARD_ATTRIBUTES),
            Bound(property = ::maximumEvents, value = maximumEvents, ceiling = HARD_EVENTS),
            Bound(
                property = ::maximumAttributesPerEvent,
                value = maximumAttributesPerEvent,
                ceiling = HARD_ATTRIBUTES_PER_EVENT,
            ),
            Bound(property = ::maximumNameLength, value = maximumNameLength, ceiling = HARD_NAME_LENGTH),
            Bound(property = ::maximumValueLength, value = maximumValueLength, ceiling = HARD_VALUE_LENGTH),
        )

    /**
     * Checks that every limit is at least 1 and does not exceed its hard ceiling.
     *
     * @receiver the validation that collects the violations.
     * @since 3.1.0
     */
    override fun ValidationScope.validate() {
        boundedAll(counts, emptyList())
    }

    /**
     * Tells whether [other] is limits with the same value for every limit.
     *
     * @param other the object to compare with.
     * @return true if [other] is equal limits.
     * @since 3.1.0
     */
    override fun equals(other: Any?): Boolean {
        if (other !is SpanLimits) return false
        return sameBounds(
            counts = counts,
            durations = emptyList(),
            otherCounts = other.counts,
            otherDurations = emptyList(),
        )
    }

    /**
     * Returns a hash of every limit, consistent with [equals].
     *
     * @return the hash.
     * @since 3.1.0
     */
    override fun hashCode(): Int = hashOfBounds(counts, emptyList())

    /**
     * Shows every limit, such as `SpanLimits(attributes=64, …)`.
     *
     * @return the limits as text.
     * @since 3.1.0
     */
    override fun toString(): String = showBounds(type = "SpanLimits", counts = counts, durations = emptyList())

    /**
     * The hard ceilings of the limits and the default limits.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * The hard ceiling of [maximumAttributes]: 1,024.
         *
         * @since 3.1.0
         */
        public const val HARD_ATTRIBUTES: Int = 1_024

        /**
         * The hard ceiling of [maximumEvents]: 1,024.
         *
         * @since 3.1.0
         */
        public const val HARD_EVENTS: Int = 1_024

        /**
         * The hard ceiling of [maximumAttributesPerEvent]: 128.
         *
         * @since 3.1.0
         */
        public const val HARD_ATTRIBUTES_PER_EVENT: Int = 128

        /**
         * The hard ceiling of [maximumNameLength]: 1,024.
         *
         * @since 3.1.0
         */
        public const val HARD_NAME_LENGTH: Int = 1_024

        /**
         * The hard ceiling of [maximumValueLength]: 8,192.
         *
         * @since 3.1.0
         */
        public const val HARD_VALUE_LENGTH: Int = 8_192

        internal const val DEFAULT_ATTRIBUTES: Int = 64
        internal const val DEFAULT_EVENTS: Int = 32
        internal const val DEFAULT_ATTRIBUTES_PER_EVENT: Int = 16
        internal const val DEFAULT_NAME_LENGTH: Int = 128
        internal const val DEFAULT_VALUE_LENGTH: Int = 256

        /**
         * The limits of a recorder that sets none.
         *
         * @since 3.1.0
         */
        public val Default: SpanLimits = SpanLimits(SpanLimitsBuilder())
    }
}
