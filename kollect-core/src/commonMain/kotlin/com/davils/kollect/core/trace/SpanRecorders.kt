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

import kotlin.time.Clock
import kotlin.time.TimeSource

/**
 * Creates a tracer that records spans and hands each to [sink] once it ended, such as the span exporter of
 * `kollect-otlp`.
 *
 * @param sink receives the recorded spans.
 * @param clock the clock that stamps the start of a span; the system clock by default.
 * @param timeSource the monotonic time source that measures the time since the start; the monotonic time source by
 *   default.
 * @param configure sets the sampler, limits, redaction, entropy and logging.
 * @return the recorder.
 * @since 3.1.0
 */
public fun spanRecorder(
    sink: SpanSink,
    clock: Clock = Clock.System,
    timeSource: TimeSource = TimeSource.Monotonic,
    configure: SpanRecorderBuilder.() -> Unit = {},
): SpanRecorder {
    val builder = SpanRecorderBuilder().apply(configure)
    return SpanRecorder(sink = sink, clock = clock, timeSource = timeSource, builder = builder)
}
