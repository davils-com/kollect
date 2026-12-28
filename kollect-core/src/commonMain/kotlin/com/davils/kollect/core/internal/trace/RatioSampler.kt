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

package com.davils.kollect.core.internal.trace

import com.davils.kollect.core.trace.Sampler
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.TraceId

private const val RANDOM_DIGITS: Int = 14
private const val HEX_RADIX: Int = 16
private const val RANDOM_VALUES: Long = 1L shl 56

internal class RatioSampler(fraction: Double) : Sampler {
    private val threshold: Long = ((1.0 - fraction) * RANDOM_VALUES).toLong()

    override fun isSampled(traceId: TraceId, operation: String, kind: SpanKind): Boolean {
        val random = traceId.value.takeLast(RANDOM_DIGITS)
        return random.toLong(HEX_RADIX) >= threshold
    }
}
