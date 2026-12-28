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

import com.davils.kollect.core.internal.trace.RatioSampler

/**
 * Decides at the root of a trace whether a [SpanRecorder] records it; every other span inherits the decision of its
 * parent.
 *
 * A sampler is called on the thread that starts a span, possibly by many at the same time, and must return quickly. A
 * sampler that throws records nothing and is counted in [SpanRecorder.failures].
 *
 * @since 3.1.0
 */
public fun interface Sampler {
    /**
     * Tells whether the trace is recorded.
     *
     * @param traceId the id of the new trace.
     * @param operation the operation of its first span, as the caller of the tracer gave it.
     * @param kind the role of its first span.
     * @return true to record the trace.
     * @since 3.1.0
     */
    public fun isSampled(traceId: TraceId, operation: String, kind: SpanKind): Boolean

    /**
     * The samplers kollect offers.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * Records every trace.
         *
         * @since 3.1.0
         */
        public val Always: Sampler = Sampler { _, _, _ -> true }

        /**
         * Records no trace that starts here; a trace a caller records is still recorded.
         *
         * @since 3.1.0
         */
        public val Never: Sampler = Sampler { _, _, _ -> false }

        /**
         * Records about [fraction] of the traces.
         *
         * The decision follows from the random part of the trace id alone, the way OpenTelemetry samples by
         * probability, so every service that sees a trace id decides alike and a higher fraction records every trace a
         * lower one records.
         *
         * @param fraction the part of the traces to record, from 0.0 for none to 1.0 for all.
         * @return the sampler.
         * @throws IllegalArgumentException if [fraction] is not between 0.0 and 1.0.
         * @since 3.1.0
         */
        public fun ratio(fraction: Double): Sampler {
            require(fraction in 0.0..1.0) { "The fraction of a sampler is between 0.0 and 1.0" }
            return RatioSampler(fraction)
        }
    }
}
