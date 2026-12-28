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

package com.davils.kollect.otlp.export

import com.davils.kollect.core.internal.limit.Bound
import com.davils.kollect.core.internal.limit.DurationBound
import com.davils.kollect.core.internal.limit.boundedAll
import com.davils.kollect.core.internal.limit.hashOfBounds
import com.davils.kollect.core.internal.limit.sameBounds
import com.davils.kollect.core.internal.limit.showBounds
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.validateOrThrow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val SUBJECT: String = "span export limits"

/**
 * The limits that bound the export of the spans of a process: how many spans and how much memory it holds while a
 * receiver is slow or unreachable, how large one request grows and how often and how long it retries.
 *
 * Every count is at least 1 and every duration is positive, and none exceeds its hard ceiling.
 *
 * @since 3.1.0
 */
public class SpanExportLimits internal constructor(builder: SpanExportLimitsBuilder) : Validatable {
    /**
     * The most spans an exporter holds while they wait to be sent or are being sent: 2,048 by default, at most
     * [HARD_QUEUED_SPANS]. A span that ends while they are all taken is dropped.
     *
     * @since 3.1.0
     */
    public val maximumQueuedSpans: Int = builder.maximumQueuedSpans

    /**
     * The most memory of the spans an exporter holds: 16 MiB by default, at most [HARD_QUEUED_BYTES]. It is estimated
     * from the texts of a span, two bytes per character, and a fixed share for the span and each attribute and event.
     *
     * @since 3.1.0
     */
    public val maximumQueuedBytes: Int = builder.maximumQueuedBytes

    /**
     * The most bytes of one OTLP request, its resource included: 1 MiB by default, at most [HARD_PAYLOAD_BYTES].
     *
     * @since 3.1.0
     */
    public val maximumPayloadBytes: Int = builder.maximumPayloadBytes

    /**
     * The most spans of one OTLP request: 512 by default, at most [HARD_SPANS_PER_PAYLOAD]. The exporter sends as soon
     * as this many spans wait.
     *
     * @since 3.1.0
     */
    public val maximumSpansPerPayload: Int = builder.maximumSpansPerPayload

    /**
     * The most attempts to send one request: 8 by default, at most [HARD_ATTEMPTS].
     *
     * @since 3.1.0
     */
    public val maximumAttempts: Int = builder.maximumAttempts

    /**
     * The longest wait between two attempts: one minute by default, at most [HARD_BACKOFF].
     *
     * @since 3.1.0
     */
    public val maximumBackoff: Duration = builder.maximumBackoff

    /**
     * The longest wait a receiver may ask for when it throttles: five minutes by default, at most [HARD_BACKOFF].
     *
     * @since 3.1.0
     */
    public val maximumRetryAfter: Duration = builder.maximumRetryAfter

    init {
        validateOrThrow(SUBJECT)
    }

    private val counts: List<Bound>
        get() = listOf(
            Bound(property = ::maximumQueuedSpans, value = maximumQueuedSpans, ceiling = HARD_QUEUED_SPANS),
            Bound(property = ::maximumQueuedBytes, value = maximumQueuedBytes, ceiling = HARD_QUEUED_BYTES),
            Bound(property = ::maximumPayloadBytes, value = maximumPayloadBytes, ceiling = HARD_PAYLOAD_BYTES),
            Bound(
                property = ::maximumSpansPerPayload,
                value = maximumSpansPerPayload,
                ceiling = HARD_SPANS_PER_PAYLOAD,
            ),
            Bound(property = ::maximumAttempts, value = maximumAttempts, ceiling = HARD_ATTEMPTS),
        )

    private val durations: List<DurationBound>
        get() = listOf(
            DurationBound(property = ::maximumBackoff, value = maximumBackoff, ceiling = HARD_BACKOFF),
            DurationBound(property = ::maximumRetryAfter, value = maximumRetryAfter, ceiling = HARD_BACKOFF),
        )

    /**
     * Checks that every count is at least 1, every duration is positive and nothing exceeds its hard ceiling.
     *
     * @receiver the validation that collects the violations.
     * @since 3.1.0
     */
    override fun ValidationScope.validate() {
        boundedAll(counts, durations)
    }

    /**
     * Tells whether [other] is limits with the same value for every limit.
     *
     * @param other the object to compare with.
     * @return true if [other] is equal limits.
     * @since 3.1.0
     */
    override fun equals(other: Any?): Boolean {
        if (other !is SpanExportLimits) return false
        return sameBounds(
            counts = counts,
            durations = durations,
            otherCounts = other.counts,
            otherDurations = other.durations,
        )
    }

    /**
     * Returns a hash of every limit, consistent with [equals].
     *
     * @return the hash.
     * @since 3.1.0
     */
    override fun hashCode(): Int = hashOfBounds(counts, durations)

    /**
     * Shows every limit, such as `SpanExportLimits(queuedSpans=2048, …)`.
     *
     * @return the limits as text.
     * @since 3.1.0
     */
    override fun toString(): String = showBounds("SpanExportLimits", counts, durations)

    /**
     * The hard ceilings of the limits and the default limits.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * The hard ceiling of [maximumQueuedSpans]: 65,536.
         *
         * @since 3.1.0
         */
        public const val HARD_QUEUED_SPANS: Int = 65_536

        /**
         * The hard ceiling of [maximumQueuedBytes]: 256 MiB.
         *
         * @since 3.1.0
         */
        public const val HARD_QUEUED_BYTES: Int = 268_435_456

        /**
         * The hard ceiling of [maximumPayloadBytes]: 16 MiB.
         *
         * @since 3.1.0
         */
        public const val HARD_PAYLOAD_BYTES: Int = 16_777_216

        /**
         * The hard ceiling of [maximumSpansPerPayload]: 10,000.
         *
         * @since 3.1.0
         */
        public const val HARD_SPANS_PER_PAYLOAD: Int = 10_000

        /**
         * The hard ceiling of [maximumAttempts]: 100.
         *
         * @since 3.1.0
         */
        public const val HARD_ATTEMPTS: Int = 100

        /**
         * The hard ceiling of [maximumBackoff] and [maximumRetryAfter]: one hour.
         *
         * @since 3.1.0
         */
        public val HARD_BACKOFF: Duration = 1.hours

        internal const val DEFAULT_QUEUED_SPANS: Int = 2_048
        internal const val DEFAULT_QUEUED_BYTES: Int = 16_777_216
        internal const val DEFAULT_PAYLOAD_BYTES: Int = 1_048_576
        internal const val DEFAULT_SPANS_PER_PAYLOAD: Int = 512
        internal const val DEFAULT_ATTEMPTS: Int = 8
        internal val DEFAULT_BACKOFF: Duration = 60.seconds
        internal val DEFAULT_RETRY_AFTER: Duration = 5.minutes

        /**
         * The limits of an exporter that sets none.
         *
         * @since 3.1.0
         */
        public val Default: SpanExportLimits = SpanExportLimits(SpanExportLimitsBuilder())
    }
}
