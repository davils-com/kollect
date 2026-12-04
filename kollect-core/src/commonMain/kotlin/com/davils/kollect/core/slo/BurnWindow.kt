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

import com.davils.kollect.core.internal.text.Decimals
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private const val HASH_FACTOR: Int = 31
private const val FAST_THRESHOLD: Double = 14.4
private const val SLOW_THRESHOLD: Double = 6.0

/**
 * One pair of windows of a multi-window, multi-burn-rate alert as the Google SRE workbook describes it: the alert
 * fires when the burn rate exceeds [threshold] over both the [long] and the [short] window, so it fires for a
 * significant burn and stops soon after the burn stops.
 *
 * A window is immutable and safe to share between threads.
 *
 * @property long the long window, which proves the burn is significant; finite and longer than [short].
 * @property short the short window, which proves the burn still goes on; positive.
 * @property threshold the burn rate the windows must exceed, positive and finite, such as 14.4 for 2 % of a
 *   30-day budget within one hour.
 * @throws IllegalArgumentException if [short] is not positive, [long] is not finite or not longer than [short], or
 *   [threshold] is not positive and finite.
 * @since 1.3.0
 */
public class BurnWindow(public val long: Duration, public val short: Duration, public val threshold: Double) {
    init {
        require(short.isPositive() && long.isFinite() && short < long) {
            "The short window of a burn is positive and shorter than its finite long window"
        }
        require(threshold.isFinite() && threshold > 0.0) { "The threshold of a burn is positive and finite" }
    }

    /**
     * Tells whether [other] is a window with the same spans and threshold.
     *
     * @param other the object to compare with.
     * @return true if [other] is an equal window.
     * @since 1.3.0
     */
    override fun equals(other: Any?): Boolean {
        if (other !is BurnWindow) return false
        return long == other.long && short == other.short && threshold.equals(other.threshold)
    }

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 1.3.0
     */
    override fun hashCode(): Int {
        val spans = HASH_FACTOR * long.hashCode() + short.hashCode()
        return HASH_FACTOR * spans + threshold.hashCode()
    }

    /**
     * Shows the window, such as `BurnWindow(1h/5m above 14.4)`.
     *
     * @return the window as text.
     * @since 1.3.0
     */
    override fun toString(): String = "BurnWindow($long/$short above ${Decimals.text(threshold)})"

    /**
     * The windows the Google SRE workbook recommends for paging and the most windows of a [BurnRate].
     *
     * @since 1.3.0
     */
    public companion object {
        /**
         * The most windows of one [BurnRate]: 8.
         *
         * @since 1.3.0
         */
        public const val MAXIMUM_WINDOWS: Int = 8

        /**
         * One hour and five minutes above 14.4, which spends 2 % of a 30-day budget within one hour.
         *
         * @since 1.3.0
         */
        public val FAST: BurnWindow = BurnWindow(long = 1.hours, short = 5.minutes, threshold = FAST_THRESHOLD)

        /**
         * Six hours and thirty minutes above 6, which spends 5 % of a 30-day budget within six hours.
         *
         * @since 1.3.0
         */
        public val SLOW: BurnWindow = BurnWindow(long = 6.hours, short = 30.minutes, threshold = SLOW_THRESHOLD)

        /**
         * [FAST] and [SLOW], the windows a [BurnRate] checks unless it is given others.
         *
         * @since 1.3.0
         */
        public val DEFAULTS: List<BurnWindow> = listOf(FAST, SLOW).immutableList()
    }
}
