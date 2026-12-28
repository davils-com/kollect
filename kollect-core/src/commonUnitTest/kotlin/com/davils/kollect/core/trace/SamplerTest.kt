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

import com.davils.kollect.core.fixture.SPAN
import com.davils.kollect.core.fixture.TRACE
import com.davils.kollect.core.fixture.recorderInto
import com.davils.kollect.core.fixture.remoteParent
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.shouldBe

private const val HALF: Double = 0.5
private const val QUARTER: Double = 0.25
private const val TRACES: Int = 4_000
private const val FEWEST: Int = 1_600
private const val MOST: Int = 2_400
private const val WORK: String = "work"
private const val PREFIX: String = "0af7651916cd43dd84"

private fun Sampler.samples(random: String): Boolean =
    isSampled(traceId = TraceId.of(PREFIX + random), operation = WORK, kind = SpanKind.Internal)

class SamplerTest : FunSpec({
    test("a ratio follows from the random part of the trace id at its threshold") {
        val half = Sampler.ratio(HALF)
        half.samples("80000000000000") shouldBe true
        half.samples("7fffffffffffff") shouldBe false
        Sampler.ratio(QUARTER).samples("c0000000000000") shouldBe true
        Sampler.ratio(QUARTER).samples("bfffffffffffff") shouldBe false
        Sampler.ratio(1.0).samples("00000000000000") shouldBe true
        Sampler.ratio(0.0).samples("ffffffffffffff") shouldBe false
    }

    test("a ratio is between none and all") {
        listOf(-HALF, 1.0 + HALF, Double.NaN).forEach { fraction ->
            shouldThrow<IllegalArgumentException> { Sampler.ratio(fraction) }
        }
    }

    test("a ratio records about its part of the traces") {
        val spans = mutableListOf<SpanRecord>()
        val recorder = recorderInto(spans) { sampler = Sampler.ratio(HALF) }
        repeat(TRACES) { recorder.start(WORK).end(SpanOutcome.Ok) }
        spans.size shouldBeInRange FEWEST..MOST
    }

    test("the root decides and every child inherits, in the process and from another service") {
        val spans = mutableListOf<SpanRecord>()
        val never = recorderInto(spans) { sampler = Sampler.Never }
        val root = never.start(WORK)
        root.context?.isSampled shouldBe false
        val child = never.start(WORK, SpanKind.Client, root.context)
        child.context?.isSampled shouldBe false
        child.context?.traceId shouldBe root.context?.traceId
        child.end(SpanOutcome.Ok)
        root.end(SpanOutcome.Ok)
        spans.shouldBeEmpty()
        never.start(WORK, SpanKind.Server, remoteParent()).end(SpanOutcome.Ok)
        spans shouldHaveSize 1
        val always = recorderInto(spans)
        always.start(WORK, SpanKind.Server, remoteParent(isSampled = false)).end(SpanOutcome.Ok)
        spans shouldHaveSize 1
    }

    test("a sampler sees the id, the operation and the role of the root only") {
        val seen = mutableListOf<Triple<TraceId, String, SpanKind>>()
        val recorder = recorderInto(mutableListOf()) {
            sampler = Sampler { traceId, operation, kind -> seen.add(Triple(traceId, operation, kind)) }
        }
        val root = recorder.start(WORK, SpanKind.Server)
        val traceId = root.context?.traceId ?: TraceId.of(SPAN + SPAN)
        recorder.start("child", SpanKind.Client, root.context)
        seen shouldBe listOf(Triple(traceId, WORK, SpanKind.Server))
        traceId.value.length shouldBe TRACE.length
    }
})
