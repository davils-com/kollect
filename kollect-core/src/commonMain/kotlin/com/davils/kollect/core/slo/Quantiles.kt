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

import com.davils.kollect.core.meter.ExplicitBounds
import com.davils.kollect.core.snapshot.HistogramPoint

/**
 * The most buckets of a histogram point whose quantile [quantile] determines: 64, the bounds of the default
 * [com.davils.kollect.core.limit.RegistryLimits.maximumBuckets] and the `+Inf` bucket.
 *
 * @since 1.3.0
 */
public const val MAXIMUM_QUANTILE_BUCKETS: Int = 64

/**
 * Estimates the [q] quantile of the values of this point from its buckets, such as the 99th percentile for 0.99.
 *
 * The bucket that holds the rank `q × count` is found and the value interpolated linearly between its bounds, as
 * `histogram_quantile` of Prometheus does, narrowed to [HistogramPoint.min] and [HistogramPoint.max] when the point
 * knows them, so the estimate never leaves the range of the recorded values. The lower bound of the first bucket is
 * the minimum, or else 0 or its upper bound, whichever is lower; the `+Inf` bucket needs the maximum. The work is
 * bounded by [MAXIMUM_QUANTILE_BUCKETS] and the function reads nothing but its arguments, so it is safe to call from
 * any thread, also on points that came from an untrusted sender.
 *
 * @receiver the point, with one count per bucket of [bounds].
 * @param q the quantile, within 0 and 1.
 * @param bounds the bounds of the family the point belongs to.
 * @return the estimate, or null if it cannot be determined: the point has no values, does not have one count per
 *   bucket of [bounds], has more than [MAXIMUM_QUANTILE_BUCKETS] buckets, a negative count, counts that do not add up
 *   to its count, a minimum or maximum that is not finite or contradicts its buckets, or the rank falls into the
 *   `+Inf` bucket of a point without a maximum.
 * @throws IllegalArgumentException if [q] is NaN or outside 0 and 1.
 * @since 1.3.0
 */
public fun HistogramPoint.quantile(q: Double, bounds: ExplicitBounds): Double? {
    require(q >= 0.0 && q <= 1.0) { "A quantile lies within 0 and 1" }
    val isMeasurable = count > 0L &&
        bucketCounts.size == bounds.bucketCount &&
        bucketCounts.size <= MAXIMUM_QUANTILE_BUCKETS &&
        isConsistent()
    if (!isMeasurable) return null
    return interpolate(q, bounds.values)
}

private fun HistogramPoint.isConsistent(): Boolean {
    var total = 0L
    var isValid = hasValidExtremes()
    bucketCounts.forEach { bucket ->
        isValid = isValid && bucket >= 0L && bucket <= Long.MAX_VALUE - total
        if (isValid) total += bucket
    }
    return isValid && total == count
}

private fun HistogramPoint.hasValidExtremes(): Boolean {
    val lowest = min ?: Double.NEGATIVE_INFINITY
    val highest = max ?: Double.POSITIVE_INFINITY
    val areFinite = min?.isFinite() != false && max?.isFinite() != false
    return areFinite && lowest <= highest
}

private fun HistogramPoint.interpolate(q: Double, bounds: List<Double>): Double? {
    val rank = q * count.toDouble()
    val cumulative = bucketCounts.runningReduce(Long::plus)
    val index = bucketCounts.indices.first { bucket -> bucketCounts[bucket] > 0L && cumulative[bucket] >= rank }
    val inBucket = bucketCounts[index]
    val before = cumulative[index] - inBucket
    val range = rangeOf(index, bounds) ?: return null
    val fraction = ((rank - before.toDouble()) / inBucket.toDouble()).coerceIn(minimumValue = 0.0, maximumValue = 1.0)
    return range.start + (range.endInclusive - range.start) * fraction
}

private fun HistogramPoint.rangeOf(index: Int, bounds: List<Double>): ClosedFloatingPointRange<Double>? {
    val upperBound = bounds.getOrNull(index) ?: max ?: return null
    val lowerBound = bounds.getOrNull(index - 1) ?: min ?: minOf(a = 0.0, b = upperBound)
    val lower = maxOf(a = lowerBound, b = min ?: lowerBound)
    val upper = minOf(a = upperBound, b = max ?: upperBound)
    return (lower..upper).takeIf { lower <= upper }
}
