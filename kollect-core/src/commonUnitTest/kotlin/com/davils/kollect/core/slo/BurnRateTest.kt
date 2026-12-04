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
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private const val THREE_NINES: Double = 0.999
private const val TOTAL: Long = 10_000L
private const val FAST_RATE: Double = 14.4
private const val SLOW_RATE: Double = 6.0
private const val TWENTY: Double = 20.0
private const val BURNING_FAST: Long = 200L
private const val AT_SLOW_RATE: Long = 60L
private const val BURNING_SLOW: Long = 61L
private const val COUNTS: Long = 100_000L
private const val PRECISION: Double = 1e-9
private const val BURN_WINDOWS: String = "[BurnWindow(1h/5m above 14.4), BurnWindow(6h/30m above 6)]"

private val threeNines: Objective = objective { target = THREE_NINES }
private val burn: BurnRate = BurnRate(threeNines)

private val fastOnly: BurnCheck = BurnCheck(firing = listOf(BurnWindow.FAST), undetermined = emptyList())

private fun withBad(bad: Long): RatioSample = RatioSample(good = TOTAL - bad, total = TOTAL)

private fun windowOf(minutes: Int): BurnWindow =
    BurnWindow(long = (minutes + 1).minutes, short = minutes.minutes, threshold = SLOW_RATE)

class BurnRateTest : FunSpec({
    test("checks the windows of the workbook by default") {
        burn.windows shouldBe BurnWindow.DEFAULTS
        BurnWindow.DEFAULTS shouldBe listOf(BurnWindow.FAST, BurnWindow.SLOW)
        BurnWindow.FAST.long shouldBe 1.hours
        BurnWindow.FAST.short shouldBe 5.minutes
        BurnWindow.FAST.threshold shouldBe FAST_RATE
        BurnWindow.SLOW.long shouldBe 6.hours
        BurnWindow.SLOW.short shouldBe 30.minutes
        BurnWindow.SLOW.threshold shouldBe SLOW_RATE
        BurnWindow.FAST.toString() shouldBe "BurnWindow(1h/5m above 14.4)"
    }

    test("checks at most eight windows and at least one") {
        val most = List(BurnWindow.MAXIMUM_WINDOWS) { index -> windowOf(index + 1) }
        BurnRate(objective = threeNines, windows = most).windows shouldBe most
        shouldThrow<IllegalArgumentException> { BurnRate(objective = threeNines, windows = most + windowOf(1)) }
        shouldThrow<IllegalArgumentException> { BurnRate(objective = threeNines, windows = emptyList()) }
    }

    test("refuses a window whose spans or threshold make no sense") {
        shouldThrow<IllegalArgumentException> { BurnWindow(long = 1.hours, short = Duration.ZERO, threshold = 1.0) }
        shouldThrow<IllegalArgumentException> { BurnWindow(long = 1.hours, short = 1.hours, threshold = 1.0) }
        shouldThrow<IllegalArgumentException> {
            BurnWindow(long = Duration.INFINITE, short = 1.hours, threshold = 1.0)
        }
        shouldThrow<IllegalArgumentException> { BurnWindow(long = 1.hours, short = 1.minutes, threshold = 0.0) }
        shouldThrow<IllegalArgumentException> {
            BurnWindow(long = 1.hours, short = 1.minutes, threshold = Double.NaN)
        }
        shouldThrow<IllegalArgumentException> {
            BurnWindow(long = 1.hours, short = 1.minutes, threshold = Double.POSITIVE_INFINITY)
        }
    }

    test("is the error ratio over the allowed ratio and undetermined without events") {
        burn.of(withBad(BURNING_FAST)) shouldBe (TWENTY plusOrMinus PRECISION)
        burn.of(withBad(0L)) shouldBe 0.0
        burn.of(RatioSample(good = 0L, total = 0L)).shouldBeNull()
        burn.exceeds(RatioSample(good = 0L, total = 0L), SLOW_RATE).shouldBeNull()
        burn.exceeds(withBad(AT_SLOW_RATE), SLOW_RATE) shouldBe false
        burn.exceeds(withBad(BURNING_SLOW), SLOW_RATE) shouldBe true
    }

    test("fires a window only when both of its spans burn") {
        val fast = BurnWindow.FAST
        val burning = withBad(BURNING_FAST)
        val calm = withBad(0L)
        val empty = RatioSample(good = 0L, total = 0L)
        burn.check(mapOf(fast.long to burning, fast.short to burning)).firing shouldBe listOf(fast)
        burn.check(mapOf(fast.long to burning, fast.short to calm)) shouldBe
            BurnCheck(firing = emptyList(), undetermined = listOf(BurnWindow.SLOW))
        burn.check(mapOf(fast.long to calm, fast.short to burning)).firing shouldBe emptyList()
        burn.check(mapOf(fast.long to calm)).undetermined shouldBe listOf(BurnWindow.SLOW)
        burn.check(mapOf(fast.short to burning)).undetermined shouldBe BurnWindow.DEFAULTS
        burn.check(mapOf(fast.long to empty, fast.short to calm)).undetermined shouldBe listOf(BurnWindow.SLOW)
        burn.check(emptyMap()).undetermined shouldBe BurnWindow.DEFAULTS
    }

    test("fires every window whose spans burn and ignores samples of other spans") {
        val samples = mapOf(
            1.hours to withBad(BURNING_FAST),
            5.minutes to withBad(BURNING_FAST),
            6.hours to withBad(BURNING_SLOW),
            30.minutes to withBad(BURNING_SLOW),
            1.minutes to withBad(TOTAL),
        )
        val check = burn.check(samples)
        check.firing shouldBe BurnWindow.DEFAULTS
        check.undetermined shouldBe emptyList()
        check.isFiring shouldBe true
        burn.check(emptyMap()).isFiring shouldBe false
    }

    test("compares, hashes and shows by value") {
        checkValue(
            BurnWindow.FAST to BurnWindow(long = 1.hours, short = 5.minutes, threshold = FAST_RATE),
            BurnWindow(long = 2.hours, short = 5.minutes, threshold = FAST_RATE),
            BurnWindow(long = 1.hours, short = 6.minutes, threshold = FAST_RATE),
            BurnWindow(long = 1.hours, short = 5.minutes, threshold = SLOW_RATE),
        )
        checkValue(
            burn to BurnRate(objective { target = THREE_NINES }),
            BurnRate(objective { target = Objective.MINIMUM_TARGET }),
            BurnRate(objective = threeNines, windows = listOf(BurnWindow.FAST)),
        )
        checkValue(
            fastOnly to BurnCheck(firing = listOf(BurnWindow.FAST), undetermined = emptyList()),
            BurnCheck(firing = emptyList(), undetermined = emptyList()),
            BurnCheck(firing = listOf(BurnWindow.FAST), undetermined = listOf(BurnWindow.SLOW)),
        )
        burn.toString() shouldBe "BurnRate(Availability(0.999), $BURN_WINDOWS)"
        BurnCheck(firing = emptyList(), undetermined = listOf(BurnWindow.FAST)).toString() shouldBe
            "BurnCheck(firing=[], undetermined=[BurnWindow(1h/5m above 14.4)])"
    }

    test("fires a window exactly when the error ratio of both spans exceeds its threshold") {
        val counts = Arb.long(0L..COUNTS)
        val window = BurnWindow.FAST
        val single = BurnRate(objective = threeNines, windows = listOf(window))
        checkAll(genA = counts, genB = counts, genC = counts, genD = counts) { longGood, longBad, shortGood, shortBad ->
            val long = RatioSample(good = longGood, total = longGood + longBad)
            val short = RatioSample(good = shortGood, total = shortGood + shortBad)
            val check = single.check(mapOf(window.long to long, window.short to short))
            val limit = window.threshold * threeNines.allowedErrorRatio
            val isLongBurning = long.errorRatio?.let { ratio -> ratio > limit }
            val isShortBurning = short.errorRatio?.let { ratio -> ratio > limit }
            check.isFiring shouldBe (isLongBurning == true && isShortBurning == true)
            val isQuiet = isLongBurning == false || isShortBurning == false
            check.undetermined.isNotEmpty() shouldBe (!isQuiet && !check.isFiring)
        }
    }
})
