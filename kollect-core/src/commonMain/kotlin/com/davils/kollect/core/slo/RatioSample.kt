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

private const val HASH_FACTOR: Int = 31

/**
 * How many events were good out of [total], such as the successful requests among all requests of a window.
 *
 * A sample holds either the events of one window or the cumulative counts of counters; [since] turns two cumulative
 * samples into the sample of the window between them. It reads no clock: the caller decides which window a sample
 * covers. A sample is immutable and safe to share between threads.
 *
 * @property good the good events, at least 0.
 * @property total every event, at least [good].
 * @throws IllegalArgumentException if [good] is negative or [total] is less than [good].
 * @since 1.3.0
 */
public class RatioSample(public val good: Long, public val total: Long) {
    init {
        require(good >= 0L) { "The good events of a sample are at least 0" }
        require(total >= good) { "The events of a sample are at least its good events" }
    }

    /**
     * The bad events, `total - good`.
     *
     * @since 1.3.0
     */
    public val bad: Long get() = total - good

    /**
     * The share of bad events, `bad / total`, or null for a sample without events, whose ratio is undetermined.
     *
     * @since 1.3.0
     */
    public val errorRatio: Double?
        get() {
            if (total == 0L) return null
            return bad.toDouble() / total.toDouble()
        }

    /**
     * Returns the sample of the window between [earlier] and this sample, both cumulative counts.
     *
     * @param earlier the cumulative counts at the start of the window.
     * @return the events of the window, or null if [earlier] has more good or more bad events than this sample, as
     *   after a reset of the counters.
     * @since 1.3.0
     */
    public fun since(earlier: RatioSample): RatioSample? {
        val isReset = earlier.good > good || earlier.bad > bad
        if (isReset) return null
        return RatioSample(good = good - earlier.good, total = total - earlier.total)
    }

    /**
     * Tells whether [other] is a sample with the same counts.
     *
     * @param other the object to compare with.
     * @return true if [other] is an equal sample.
     * @since 1.3.0
     */
    override fun equals(other: Any?): Boolean {
        if (other !is RatioSample) return false
        return good == other.good && total == other.total
    }

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 1.3.0
     */
    override fun hashCode(): Int = HASH_FACTOR * good.hashCode() + total.hashCode()

    /**
     * Shows the sample, such as `RatioSample(999/1000)`.
     *
     * @return the sample as text.
     * @since 1.3.0
     */
    override fun toString(): String = "RatioSample($good/$total)"
}
