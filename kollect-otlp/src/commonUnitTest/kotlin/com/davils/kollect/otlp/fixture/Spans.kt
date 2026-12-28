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

package com.davils.kollect.otlp.fixture

import com.davils.kollect.core.trace.SpanContext
import com.davils.kollect.core.trace.SpanEvent
import com.davils.kollect.core.trace.SpanId
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.SpanRecord
import com.davils.kollect.core.trace.TraceId
import com.davils.kore.core.annotation.DavilsInternal
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Instant

internal const val TRACE: String = "0af7651916cd43dd8448eb211c80319c"
internal const val PARENT: String = "b7ad6b7169203331"
internal const val SPAN: String = "00f067aa0ba902b7"

internal val SPAN_START: Instant = Instant.fromEpochSeconds(epochSeconds = 1_700_000_000L, nanosecondAdjustment = 1L)

internal fun contextOf(id: String, isSampled: Boolean = true, isRemote: Boolean = false): SpanContext = SpanContext(
    traceId = TraceId.of(TRACE),
    spanId = SpanId.of(id),
    isSampled = isSampled,
    isRemote = isRemote,
)

internal fun spanOf(
    operation: String = "work",
    kind: SpanKind = SpanKind.Internal,
    parent: SpanContext? = null,
    outcome: SpanOutcome = SpanOutcome.Ok,
    attributes: List<Pair<String, String>> = emptyList(),
    events: List<SpanEvent> = emptyList(),
    dropped: Int = 0,
): SpanRecord = SpanRecord(
    context = contextOf(SPAN),
    parent = parent,
    operation = operation,
    kind = kind,
    period = SPAN_START..SPAN_START + 2.nanoseconds,
    outcome = outcome,
    attributes = attributes,
    events = events,
    droppedAttributes = dropped,
    droppedEvents = dropped,
)

internal fun richSpan(): SpanRecord = spanOf(
    operation = "kortex.server.route",
    kind = SpanKind.Server,
    parent = contextOf(PARENT, isRemote = true),
    outcome = SpanOutcome.Error,
    attributes = listOf("http.request.method" to "GET", "empty" to "", "text" to "Größe 🚀"),
    events = listOf(
        SpanEvent(
            name = "retry",
            time = SPAN_START + 1.nanoseconds,
            attributes = listOf("attempt" to "2"),
            droppedAttributes = 3,
        ),
    ),
    dropped = 1,
)
