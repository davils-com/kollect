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

package com.davils.kollect.core.fixture

import com.davils.kollect.core.trace.SpanContext
import com.davils.kollect.core.trace.SpanId
import com.davils.kollect.core.trace.SpanRecord
import com.davils.kollect.core.trace.SpanRecorder
import com.davils.kollect.core.trace.SpanRecorderBuilder
import com.davils.kollect.core.trace.SpanSink
import com.davils.kollect.core.trace.TraceId
import com.davils.kollect.core.trace.spanRecorder
import com.davils.kore.testing.TestClock

internal const val TRACE: String = "0af7651916cd43dd8448eb211c80319c"
internal const val SPAN: String = "b7ad6b7169203331"

internal fun remoteParent(isSampled: Boolean = true): SpanContext = SpanContext(
    traceId = TraceId.of(TRACE),
    spanId = SpanId.of(SPAN),
    isSampled = isSampled,
    isRemote = true,
)

internal fun recorderInto(
    spans: MutableList<SpanRecord>,
    clock: TestClock = testClock(),
    configure: SpanRecorderBuilder.() -> Unit = {},
): SpanRecorder = spanRecorder(
    sink = SpanSink { span -> spans.add(span) },
    clock = clock,
    timeSource = clock.timeSource,
    configure = configure,
)
