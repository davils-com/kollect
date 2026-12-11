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

@file:OptIn(DavilsInternal::class)

package com.davils.kollect.core.slo

import com.davils.kollect.core.meter.ExplicitBounds
import com.davils.kollect.core.name.Labels
import com.davils.kollect.core.snapshot.HistogramPoint
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.numericDouble
import io.kotest.property.checkAll
import kotlin.time.Instant

private const val MEDIAN: Double = 0.5
private const val P99: Double = 0.99
private const val ONE_AND_A_HALF: Double = 1.5
private const val FOUR: Double = 4.0
private const val TEN: Long = 10L
private const val LOWEST: Double = 1.2
private const val HIGHEST: Double = 1.8
private const val ABOVE_EVERY_BOUND: Double = 9.0
private const val PRECISION: Double = 1e-9
private const val NEAR_FOUR: Double = 3.98
private const val MOST_GENERATED_BUCKETS: Int = 12
private const val MOST_PER_BUCKET: Long = 1_000L

private val bounds: ExplicitBounds = ExplicitBounds.of(1.0, 2.0, FOUR)

private fun point(buckets: List<Long>, min: Double? = null, max: Double? = null, count: Long = buckets.sum()) =
    HistogramPoint(
        labels = Labels.EMPTY,
        start = Instant.fromEpochSeconds(0L),
        count = count,
        sum = 0.0,
        min = min,
        max = max,
        bucketCounts = buckets,
    )

private fun boundsOf(size: Int): ExplicitBounds = ExplicitBounds.of(List(size) { index -> index.toDouble() + 1.0 })

private val quantiles: Arb<Double> = Arb.numericDouble(min = 0.0, max = 1.0)
private val generatedCounts: Arb<List<Long>> = Arb
    .list(Arb.long(0L..MOST_PER_BUCKET), 1..MOST_GENERATED_BUCKETS)
    .map { buckets -> listOf(buckets.first() + 1L) + buckets.drop(1) }

private fun Double?.orFail(): Double = this ?: error("The quantile was not determined")

class QuantileTest : FunSpec({
    test("interpolates within the bucket that holds the rank") {
        val single = point(listOf(0L, TEN, 0L, 0L))
        single.quantile(MEDIAN, bounds) shouldBe ONE_AND_A_HALF
        single.quantile(0.0, bounds) shouldBe 1.0
        single.quantile(1.0, bounds) shouldBe 2.0
        point(listOf(TEN, 0L, 0L, 0L)).quantile(MEDIAN, bounds) shouldBe MEDIAN
        point(listOf(0L, 0L, TEN, 0L)).quantile(P99, bounds) shouldBe (NEAR_FOUR plusOrMinus PRECISION)
    }

    test("stays within the minimum and the maximum the point knows") {
        val known = point(listOf(0L, TEN, 0L, 0L), min = LOWEST, max = HIGHEST)
        known.quantile(0.0, bounds) shouldBe LOWEST
        known.quantile(1.0, bounds) shouldBe HIGHEST
        known.quantile(MEDIAN, bounds) shouldBe (ONE_AND_A_HALF plusOrMinus PRECISION)
        point(listOf(TEN, 0L, 0L, 0L), min = MEDIAN).quantile(0.0, bounds) shouldBe MEDIAN
    }

    test("needs the maximum for the rank in the bucket above every bound") {
        point(listOf(0L, 0L, 0L, TEN)).quantile(MEDIAN, bounds) shouldBe null
        point(listOf(0L, 0L, 0L, TEN), max = ABOVE_EVERY_BOUND).quantile(1.0, bounds) shouldBe ABOVE_EVERY_BOUND
        point(listOf(0L, 0L, 0L, TEN), max = ABOVE_EVERY_BOUND).quantile(0.0, bounds) shouldBe FOUR
    }

    test("starts the first bucket at zero or at its bound, whichever is lower") {
        val negative = ExplicitBounds.of(-1.0)
        point(listOf(TEN, 0L)).quantile(MEDIAN, negative) shouldBe -1.0
        point(listOf(TEN)).quantile(MEDIAN, ExplicitBounds.of()) shouldBe null
        point(listOf(TEN), min = 1.0, max = 2.0).quantile(MEDIAN, ExplicitBounds.of()) shouldBe ONE_AND_A_HALF
    }

    test("is undetermined for a point without values or with counts that do not match") {
        point(listOf(0L, 0L, 0L, 0L)).quantile(MEDIAN, bounds) shouldBe null
        point(listOf(TEN, 0L, 0L)).quantile(MEDIAN, bounds) shouldBe null
        point(listOf(TEN, -1L, 1L, 0L)).quantile(MEDIAN, bounds) shouldBe null
        point(listOf(TEN, 0L, 0L, 0L), count = TEN + 1L).quantile(MEDIAN, bounds) shouldBe null
        point(listOf(Long.MAX_VALUE, 1L, 0L, 0L), count = Long.MAX_VALUE).quantile(MEDIAN, bounds) shouldBe null
    }

    test("is undetermined for extremes that are not finite or contradict the buckets") {
        val buckets = listOf(0L, TEN, 0L, 0L)
        point(buckets, min = Double.NaN).quantile(MEDIAN, bounds) shouldBe null
        point(buckets, max = Double.POSITIVE_INFINITY).quantile(MEDIAN, bounds) shouldBe null
        point(buckets, min = HIGHEST, max = LOWEST).quantile(MEDIAN, bounds) shouldBe null
        point(buckets, min = ABOVE_EVERY_BOUND).quantile(MEDIAN, bounds) shouldBe null
        point(buckets, max = MEDIAN).quantile(MEDIAN, bounds) shouldBe null
    }

    test("determines points of up to 64 buckets and no more") {
        val most = boundsOf(MAXIMUM_QUANTILE_BUCKETS - 1)
        val atLimit = point(List(MAXIMUM_QUANTILE_BUCKETS) { 1L }, max = MAXIMUM_QUANTILE_BUCKETS.toDouble())
        atLimit.quantile(1.0, most) shouldBe MAXIMUM_QUANTILE_BUCKETS.toDouble()
        val past = boundsOf(MAXIMUM_QUANTILE_BUCKETS)
        val pastLimit = point(List(MAXIMUM_QUANTILE_BUCKETS + 1) { 1L }, max = MAXIMUM_QUANTILE_BUCKETS + 1.0)
        pastLimit.quantile(1.0, past) shouldBe null
    }

    test("refuses a quantile outside 0 and 1") {
        val any = point(listOf(TEN, 0L, 0L, 0L))
        shouldThrow<IllegalArgumentException> { any.quantile(-MEDIAN, bounds) }
        shouldThrow<IllegalArgumentException> { any.quantile(1.0 + MEDIAN, bounds) }
        shouldThrow<IllegalArgumentException> { any.quantile(Double.NaN, bounds) }
    }

    test("grows with the quantile and stays within the minimum and the maximum") {
        checkAll(generatedCounts, quantiles, quantiles) { buckets, first, second ->
            val family = boundsOf(buckets.size - 1)
            val lowest = buckets.indexOfFirst { bucket -> bucket > 0L }.toDouble() + MEDIAN
            val highest = buckets.indexOfLast { bucket -> bucket > 0L }.toDouble() + MEDIAN
            val sampled = point(buckets, min = lowest, max = highest)
            val lower = sampled.quantile(minOf(a = first, b = second), family).orFail()
            val upper = sampled.quantile(maxOf(a = first, b = second), family).orFail()
            (lower <= upper) shouldBe true
            (lower >= lowest && upper <= highest) shouldBe true
        }
    }

    test("grows with the quantile and stays within the bounds of a point without extremes") {
        checkAll(generatedCounts, quantiles, quantiles) { buckets, first, second ->
            val family = boundsOf(buckets.size)
            val sampled = point(buckets + 0L)
            val lower = sampled.quantile(minOf(a = first, b = second), family).orFail()
            val upper = sampled.quantile(maxOf(a = first, b = second), family).orFail()
            (lower <= upper) shouldBe true
            (lower >= 0.0 && upper <= buckets.size.toDouble()) shouldBe true
        }
    }
})
