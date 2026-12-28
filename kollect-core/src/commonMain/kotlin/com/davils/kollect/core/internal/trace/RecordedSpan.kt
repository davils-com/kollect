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

package com.davils.kollect.core.internal.trace

import com.davils.kollect.core.trace.Span
import com.davils.kollect.core.trace.SpanContext
import com.davils.kollect.core.trace.SpanEvent
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.SpanRecord
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import kotlin.time.Instant

internal class RecordedSpan(
    private val origin: SpanOrigin,
    private val rules: SpanRules,
    private val onEnd: (SpanRecord) -> Unit,
) : Span {
    private val guard: Guard = guard()
    private val attributes: OrderedMap<String, String> = OrderedMap()
    private val events: MutableList<SpanEvent> = mutableListOf()
    private var droppedAttributes: Int = 0
    private var droppedEvents: Int = 0
    private var isEnded: Boolean = false

    override val context: SpanContext get() = origin.context

    override fun attribute(key: String, value: String) {
        val recorded = rules.valueOf(key, value)
        guard.locked { if (!isEnded) add(key, recorded) }
    }

    override fun event(name: String, attributes: Map<String, String>) {
        val event = rules.eventOf(name, origin.now(), attributes)
        guard.locked { if (!isEnded) add(event) }
    }

    override fun end(outcome: SpanOutcome) {
        val time = origin.now()
        val record = guard.locked { closed(outcome, time) }
        if (record != null) onEnd(record)
    }

    private fun add(key: String, value: String?) {
        val isRoomy = attributes.size < rules.limits.maximumAttributes || key in attributes
        val isAdded = value != null && isRoomy
        if (isAdded) attributes[key] = value
        if (!isAdded) droppedAttributes += 1
    }

    private fun add(event: SpanEvent?) {
        val isAdded = event != null && events.size < rules.limits.maximumEvents
        if (isAdded) events.add(event)
        if (!isAdded) droppedEvents += 1
    }

    private fun closed(outcome: SpanOutcome, time: Instant): SpanRecord? {
        if (isEnded) return null
        isEnded = true
        return recordOf(outcome, time)
    }

    private fun recordOf(outcome: SpanOutcome, time: Instant): SpanRecord = SpanRecord(
        context = origin.context,
        parent = origin.parent,
        operation = origin.operation,
        kind = origin.kind,
        period = origin.start..time,
        outcome = outcome,
        attributes = attributes.entries,
        events = events,
        droppedAttributes = droppedAttributes,
        droppedEvents = droppedEvents,
    )
}
