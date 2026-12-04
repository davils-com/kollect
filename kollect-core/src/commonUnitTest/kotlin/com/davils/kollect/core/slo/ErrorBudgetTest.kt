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
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.numericDouble
import io.kotest.property.checkAll

private const val THREE_NINES: Double = 0.999
private const val TOTAL: Long = 1_000L
private const val OVERSPENT: Long = 990L
private const val COUNTS: Long = 1_000_000L
private const val PRECISION: Double = 1e-9
private const val ONE_THOUSANDTH: Double = 0.001
private const val OVERSPENT_REMAINING: Double = -9.0

private val targets: Arb<Double> =
    Arb.numericDouble(min = Objective.MINIMUM_TARGET, max = Objective.MAXIMUM_TARGET)
private val threeNines: Objective = objective { target = THREE_NINES }

class ErrorBudgetTest : FunSpec({
    test("is spent exactly by the bad events the objective allows") {
        val budget = ErrorBudget(objective = threeNines, sample = RatioSample(good = TOTAL - 1L, total = TOTAL))
        budget.allowedErrorRatio shouldBe ONE_THOUSANDTH
        budget.allowedErrors shouldBe 1.0
        budget.consumed shouldBe 1.0
        budget.remaining shouldBe 0.0
        budget.isExhausted shouldBe true
        budget.toString() shouldBe "ErrorBudget(Availability(0.999), RatioSample(999/1000), remaining=0)"
    }

    test("is whole without events and negative when overspent") {
        val untouched = ErrorBudget(objective = threeNines, sample = RatioSample(good = 0L, total = 0L))
        untouched.consumed shouldBe 0.0
        untouched.remaining shouldBe 1.0
        untouched.isExhausted shouldBe false
        val overspent = ErrorBudget(objective = threeNines, sample = RatioSample(good = OVERSPENT, total = TOTAL))
        overspent.remaining shouldBe (OVERSPENT_REMAINING plusOrMinus PRECISION)
        overspent.isExhausted shouldBe true
    }

    test("compares, hashes and shows by value") {
        val sample = RatioSample(good = TOTAL, total = TOTAL)
        checkValue(
            ErrorBudget(threeNines, sample) to ErrorBudget(objective { target = THREE_NINES }, sample),
            ErrorBudget(objective { target = Objective.MINIMUM_TARGET }, sample),
            ErrorBudget(threeNines, RatioSample(good = 0L, total = TOTAL)),
        )
    }

    test("splits into what is consumed and what remains and is exhausted once all is consumed") {
        val counts = Arb.long(0L..COUNTS)
        checkAll(targets, counts, counts) { chosen, good, bad ->
            val budget = ErrorBudget(objective { target = chosen }, RatioSample(good = good, total = good + bad))
            val whole = budget.consumed + budget.remaining
            whole shouldBe (1.0 plusOrMinus PRECISION)
            (budget.consumed >= 0.0) shouldBe true
            budget.isExhausted shouldBe (budget.consumed >= 1.0)
            val isWithinAllowance = bad.toDouble() <= budget.allowedErrors * (1.0 + PRECISION)
            val isBelowAllowance = bad.toDouble() < budget.allowedErrors * (1.0 - PRECISION)
            if (isBelowAllowance) budget.isExhausted shouldBe false
            if (!isWithinAllowance) budget.isExhausted shouldBe true
        }
    }
})
