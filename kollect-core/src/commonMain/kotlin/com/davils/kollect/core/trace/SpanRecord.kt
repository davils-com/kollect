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
 * A span that ended, as a [SpanRecorder] hands it to its [SpanSink].
 *
 * A record is immutable and within the [com.davils.kollect.core.limit.SpanLimits] of its recorder. Its texts hold no
 * control characters and no lone surrogates, and sensitive attribute values are already redacted.
 *
 * @property context the identity of the span.
 * @property parent the context the span was started with, or null for the root of a trace.
 * @property operation the name of the operation, or [INVALID_OPERATION] if the tracer was given an invalid one.
 * @property kind the role of the span.
 * @param period when the span started and ended.
 * @property outcome how the work ended.
 * @param attributes the attributes.
 * @param events the events.
 * @property droppedAttributes the attributes left out because they were invalid or beyond the limits.
 * @property droppedEvents the events left out because they were invalid or beyond the limits.
 * @since 3.1.0
 */
public class SpanRecord @DavilsInternal public constructor(
    public val context: SpanContext,
    public val parent: SpanContext?,
    public val operation: String,
    public val kind: SpanKind,
    period: ClosedRange<Instant>,
    public val outcome: SpanOutcome,
    attributes: List<Pair<String, String>>,
    events: List<SpanEvent>,
    public val droppedAttributes: Int,
    public val droppedEvents: Int,
) {
    /**
     * When the span started.
     *
     * @since 3.1.0
     */
    public val start: Instant = period.start

    /**
     * When the span ended: [start] and the time that passed on the monotonic time source, so never before [start].
     *
     * @since 3.1.0
     */
    public val end: Instant = period.endInclusive

    /**
     * The attributes, each key once, in the order they were first added.
     *
     * @since 3.1.0
     */
    public val attributes: List<Pair<String, String>> = attributes.immutableList()

    /**
     * The events in the order they were added.
     *
     * @since 3.1.0
     */
    public val events: List<SpanEvent> = events.immutableList()

    private val fields: List<Any?>
        get() = listOf(
            context,
            parent,
            operation,
            kind,
            start,
            end,
            outcome,
            attributes,
            events,
            droppedAttributes,
            droppedEvents,
        )

    /**
     * Tells whether [other] is an equal record.
     *
     * @param other the object to compare with.
     * @return true if every part is equal.
     * @since 3.1.0
     */
    override fun equals(other: Any?): Boolean = other is SpanRecord && fields == other.fields

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 3.1.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the span with the number of its attributes and events, never their values.
     *
     * @return the span as text.
     * @since 3.1.0
     */
    override fun toString(): String =
        "SpanRecord(${SafeText.quoted(operation)}, $kind, ${context.traceparent}, $outcome, " +
            "${attributes.size} attributes, ${events.size} events)"

    /**
     * The names kollect gives.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * The operation of a span that was started with an empty or too long name or one with control characters or
         * lone surrogates: `invalid`. The span is kept, because its children would lose their parent without it.
         *
         * @since 3.1.0
         */
        public const val INVALID_OPERATION: String = "invalid"
    }
}
