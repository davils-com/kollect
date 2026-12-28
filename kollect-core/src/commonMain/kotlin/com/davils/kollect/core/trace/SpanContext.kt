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

package com.davils.kollect.core.trace

import com.davils.kollect.core.internal.trace.Traceparent

/**
 * The identity of a span that travels to its children, within the process and to other services: the trace it belongs
 * to, its own id and whether the trace is recorded.
 *
 * A context is the parent of the spans started with it, see [Tracer.start]. Between services it travels as the header
 * `traceparent` of the W3C Trace Context: write [traceparent] into an outgoing request and read an incoming one with
 * [parse]. kollect neither reads nor writes `tracestate`; an application that forwards it does so itself.
 *
 * A context is immutable and carries no attribute, so it is safe to log and to send.
 *
 * @property traceId the id of the trace.
 * @property spanId the id of the span, the parent of the spans started with this context.
 * @property isSampled whether the trace is recorded; decided at the root of the trace and inherited by every span.
 * @property isRemote whether the context came from another process.
 * @since 3.1.0
 */
public class SpanContext(
    public val traceId: TraceId,
    public val spanId: SpanId,
    public val isSampled: Boolean,
    public val isRemote: Boolean = false,
) {
    private val fields: List<Any>
        get() = listOf(traceId, spanId, isSampled, isRemote)

    /**
     * The value of the header `traceparent` for this context, in version `00`, such as
     * `00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01`.
     *
     * @since 3.1.0
     */
    public val traceparent: String get() = Traceparent.textOf(this)

    /**
     * Tells whether [other] is an equal context.
     *
     * @param other the object to compare with.
     * @return true if [other] has the same ids, sampling and origin.
     * @since 3.1.0
     */
    override fun equals(other: Any?): Boolean = other is SpanContext && fields == other.fields

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 3.1.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the context, such as `SpanContext(00-0af7…-b7ad…-01, isRemote=true)`.
     *
     * @return the context as text.
     * @since 3.1.0
     */
    override fun toString(): String = "SpanContext($traceparent, isRemote=$isRemote)"

    /**
     * Reads contexts.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * Reads the value of the header `traceparent` another service sent, as the remote parent of the spans of this
         * process.
         *
         * A value of version `00` has exactly 55 characters; one of a later version may carry more fields, which are
         * ignored. Upper-case digits, an id of zeros and the version `ff` are refused. Of the flags only the sampled
         * flag is read. The work is constant, however long [traceparent] is.
         *
         * The sampled flag is the word of the caller: a service that does not trust its callers starts a new trace
         * instead of passing their context on, so that they cannot decide what it records.
         *
         * @param traceparent the value of the header, which may come from an attacker.
         * @return the context, or null if [traceparent] breaks the format.
         * @since 3.1.0
         */
        public fun parse(traceparent: String): SpanContext? = Traceparent.contextOf(traceparent)
    }
}
