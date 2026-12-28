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

import com.davils.kollect.core.fixture.checkValue
import com.davils.kollect.core.fixture.remoteParent
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import kotlin.time.Instant

private const val PRIVATE: String = "private"

private val FIRST: Instant = Instant.fromEpochSeconds(1L)
private val LAST: Instant = Instant.fromEpochSeconds(2L)
private val ATTRIBUTES: List<Pair<String, String>> = listOf("k" to PRIVATE)

private fun eventOf(
    name: String = "retry",
    time: Instant = FIRST,
    attributes: List<Pair<String, String>> = ATTRIBUTES,
    dropped: Int = 0,
): SpanEvent = SpanEvent(name = name, time = time, attributes = attributes, droppedAttributes = dropped)

private fun recordOf(
    context: SpanContext = remoteParent(),
    parent: SpanContext? = remoteParent(),
    operation: String = "a",
    period: ClosedRange<Instant> = FIRST..LAST,
    attributes: List<Pair<String, String>> = ATTRIBUTES,
    events: List<SpanEvent> = listOf(eventOf()),
    droppedAttributes: Int = 0,
    droppedEvents: Int = 0,
): SpanRecord = SpanRecord(
    context = context,
    parent = parent,
    operation = operation,
    kind = SpanKind.Server,
    period = period,
    outcome = SpanOutcome.Ok,
    attributes = attributes,
    events = events,
    droppedAttributes = droppedAttributes,
    droppedEvents = droppedEvents,
)

class SpanValueTest : FunSpec({
    test("events compare by every part and never show their attributes") {
        checkValue(
            eventOf() to eventOf(),
            eventOf(name = "other"),
            eventOf(time = LAST),
            eventOf(attributes = emptyList()),
            eventOf(dropped = 1),
        )
        eventOf().toString() shouldNotContain PRIVATE
        eventOf(name = "a\nb").toString() shouldNotContain "\n"
    }

    test("records compare by every part and never show their attributes") {
        checkValue(
            recordOf() to recordOf(),
            recordOf(context = remoteParent(isSampled = false)),
            recordOf(parent = null),
            recordOf(operation = "b"),
            recordOf(period = LAST..LAST),
            recordOf(period = FIRST..FIRST),
            recordOf(attributes = emptyList()),
            recordOf(events = emptyList()),
            recordOf(droppedAttributes = 1),
            recordOf(droppedEvents = 1),
        )
        recordOf().toString() shouldNotContain PRIVATE
        recordOf().toString() shouldBe
            "SpanRecord(\"a\", Server, ${remoteParent().traceparent}, Ok, 1 attributes, 1 events)"
    }
})
