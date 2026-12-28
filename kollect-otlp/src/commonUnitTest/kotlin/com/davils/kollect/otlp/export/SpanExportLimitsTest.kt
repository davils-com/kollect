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

package com.davils.kollect.otlp.export

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val CHANGED: Int = 2

private val ceilings: List<Pair<Int, SpanExportLimitsBuilder.(Int) -> Unit>> = listOf(
    SpanExportLimits.HARD_QUEUED_SPANS to { value -> maximumQueuedSpans = value },
    SpanExportLimits.HARD_QUEUED_BYTES to { value -> maximumQueuedBytes = value },
    SpanExportLimits.HARD_PAYLOAD_BYTES to { value -> maximumPayloadBytes = value },
    SpanExportLimits.HARD_SPANS_PER_PAYLOAD to { value -> maximumSpansPerPayload = value },
    SpanExportLimits.HARD_ATTEMPTS to { value -> maximumAttempts = value },
)

class SpanExportLimitsTest : FunSpec({
    test("accept every hard ceiling and refuse one more and none") {
        ceilings.forEach { [ceiling, set] ->
            spanExportLimits { set(ceiling) } shouldNotBe SpanExportLimits.Default
            shouldThrow<ValidationException> { spanExportLimits { set(ceiling + 1) } }
            shouldThrow<ValidationException> { spanExportLimits { set(0) } }
        }
        spanExportLimits { maximumBackoff = SpanExportLimits.HARD_BACKOFF } shouldNotBe SpanExportLimits.Default
        shouldThrow<ValidationException> {
            spanExportLimits { maximumBackoff = SpanExportLimits.HARD_BACKOFF + 1.seconds }
        }
        shouldThrow<ValidationException> { spanExportLimits { maximumRetryAfter = Duration.ZERO } }
    }

    test("compare, show and start from their base") {
        val limits = spanExportLimits { maximumAttempts = CHANGED }
        spanExportLimits(limits) { maximumQueuedSpans = CHANGED }.maximumAttempts shouldBe CHANGED
        SpanExportLimits.Default.equals(1) shouldBe false
        spanExportLimits { } shouldBe SpanExportLimits.Default
        spanExportLimits { }.hashCode() shouldBe SpanExportLimits.Default.hashCode()
        limits.toString() shouldContain "attempts=$CHANGED"
    }
})
