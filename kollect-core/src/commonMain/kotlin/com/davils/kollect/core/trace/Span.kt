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

/**
 * A unit of work that a [Tracer] started.
 *
 * A span is ended once; ending it again does nothing. Attribute values may come from a caller, so a tracer that shows
 * them escapes them.
 *
 * @since 1.0.0
 */
public interface Span {
    /**
     * The identity of the span, the parent of the spans that belong to it and, as [SpanContext.traceparent], what an
     * outgoing request carries; null when the tracer knows no trace contexts, which is the default. A caller that finds
     * null passes on the context it was called with.
     *
     * @since 3.1.0
     */
    public val context: SpanContext? get() = null

    /**
     * Adds the attribute [key] with [value].
     *
     * @param key the key, such as `http.request.method`.
     * @param value the value.
     * @since 1.0.0
     */
    public fun attribute(key: String, value: String)

    /**
     * Adds an event that happens now; a tracer that records no events ignores it, which is the default.
     *
     * @param name the name of the event, such as `retry`.
     * @param attributes the attributes of the event.
     * @since 3.1.0
     */
    public fun event(name: String, attributes: Map<String, String> = emptyMap()) {
    }

    /**
     * Ends the span with [outcome].
     *
     * @param outcome how the work ended.
     * @since 1.0.0
     */
    public fun end(outcome: SpanOutcome)
}
