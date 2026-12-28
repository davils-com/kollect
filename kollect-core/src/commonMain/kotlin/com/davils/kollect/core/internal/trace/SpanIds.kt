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

import com.davils.kollect.core.trace.SpanId
import com.davils.kollect.core.trace.TraceId
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.random.Entropy
import com.davils.kore.core.random.SecureEntropy

internal class SpanIds(private val entropy: Entropy, private val failures: RecorderFailures) {
    fun traceId(): TraceId {
        val high = drawn().toHexString()
        return TraceId.of(high + drawnNonZero())
    }

    fun spanId(): SpanId = SpanId.of(drawnNonZero())

    private fun drawnNonZero(): String {
        val bits = drawn().takeIf { drawn -> drawn != 0L } ?: 1L
        return bits.toHexString()
    }

    private fun drawn(): Long {
        val drawn = isolated { entropy.nextLong() }
        return drawn.getOrElse { cause ->
            failures.failed(hook = RecorderHook.Entropy, instance = entropy, cause = cause)
            SecureEntropy.nextLong()
        }
    }
}
