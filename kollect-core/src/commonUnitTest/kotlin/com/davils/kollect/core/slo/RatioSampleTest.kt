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

package com.davils.kollect.core.slo

import com.davils.kollect.core.fixture.checkValue
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll

private const val GOOD: Long = 999L
private const val TOTAL: Long = 1_000L
private const val COUNTS: Long = 1_000_000L
private const val ONE_THOUSANDTH: Double = 0.001

class RatioSampleTest : FunSpec({
    test("counts its bad events and their share") {
        val sample = RatioSample(good = GOOD, total = TOTAL)
        sample.bad shouldBe 1L
        sample.errorRatio shouldBe ONE_THOUSANDTH
        sample.toString() shouldBe "RatioSample(999/1000)"
        RatioSample(good = 0L, total = 0L).errorRatio.shouldBeNull()
        RatioSample(good = Long.MAX_VALUE, total = Long.MAX_VALUE).errorRatio shouldBe 0.0
    }

    test("refuses negative good events and fewer events than good ones") {
        shouldThrow<IllegalArgumentException> { RatioSample(good = -1L, total = 0L) }
        shouldThrow<IllegalArgumentException> { RatioSample(good = TOTAL, total = GOOD) }
    }

    test("compares, hashes and shows by value") {
        checkValue(
            RatioSample(good = GOOD, total = TOTAL) to RatioSample(good = GOOD, total = TOTAL),
            RatioSample(good = GOOD - 1L, total = TOTAL),
            RatioSample(good = GOOD, total = TOTAL + 1L),
        )
    }

    test("between two cumulative samples holds the events of the window and nothing after a reset") {
        val counts = Arb.long(0L..COUNTS)
        checkAll(genA = counts, genB = counts, genC = counts, genD = counts) { oldGood, oldBad, newGood, newBad ->
            val earlier = RatioSample(good = oldGood, total = oldGood + oldBad)
            val later = RatioSample(
                good = oldGood + newGood,
                total = oldGood + oldBad + newGood + newBad,
            )
            later.since(earlier) shouldBe RatioSample(good = newGood, total = newGood + newBad)
            val isResetOfGood = newGood > 0L
            val isResetOfBad = newBad > 0L
            (earlier.since(later) == null) shouldBe (isResetOfGood || isResetOfBad)
        }
    }

    test("between samples where only the bad events fell back is a reset") {
        val earlier = RatioSample(good = 1L, total = TOTAL)
        val later = RatioSample(good = GOOD, total = TOTAL)
        later.since(earlier).shouldBeNull()
        earlier.since(later).shouldBeNull()
    }
})
