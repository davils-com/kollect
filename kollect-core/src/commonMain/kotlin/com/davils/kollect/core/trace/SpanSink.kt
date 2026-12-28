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
 * Receives the spans a [SpanRecorder] recorded, each once it ended, such as the span exporter of `kollect-otlp`.
 *
 * A sink is called on the thread that ended the span, possibly by many at the same time. It must return quickly and
 * never wait: whatever it does delays the work that was traced. A sink that throws loses the span and is counted in
 * [SpanRecorder.failures].
 *
 * @since 3.1.0
 */
public fun interface SpanSink {
    /**
     * Receives [span].
     *
     * @param span the ended span.
     * @since 3.1.0
     */
    public fun accept(span: SpanRecord)
}
