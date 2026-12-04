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

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList
import kotlin.time.Duration

private const val HASH_FACTOR: Int = 31

/**
 * Measures how fast the error budget of an [objective] burns and checks the multi-window, multi-burn-rate alerts of
 * the Google SRE workbook over [windows].
 *
 * The burn rate of a window is its error ratio divided by the allowed error ratio: 1 spends the budget exactly over
 * the period of the objective, 14.4 spends a 30-day budget in a little over two days. Everything is pure computation
 * on the samples the caller hands in; nothing reads a clock. A burn rate is immutable and safe to share between
 * threads.
 *
 * @property objective the objective whose budget burns.
 * @param windows the windows to check, 1 to [BurnWindow.MAXIMUM_WINDOWS]; [BurnWindow.DEFAULTS] by default.
 * @throws IllegalArgumentException if [windows] is empty or holds more than [BurnWindow.MAXIMUM_WINDOWS] windows.
 * @since 1.3.0
 */
public class BurnRate(public val objective: Objective, windows: List<BurnWindow> = BurnWindow.DEFAULTS) {
    init {
        require(windows.isNotEmpty() && windows.size <= BurnWindow.MAXIMUM_WINDOWS) {
            "A burn rate checks 1 to ${BurnWindow.MAXIMUM_WINDOWS} windows"
        }
    }

    /**
     * The windows this burn rate checks, in the order they were given.
     *
     * @since 1.3.0
     */
    public val windows: List<BurnWindow> = windows.immutableList()

    /**
     * Returns the burn rate over the events of [sample], `errorRatio / allowedErrorRatio`.
     *
     * @param sample the events of one window.
     * @return the burn rate, at least 0, or null for a sample without events.
     * @since 1.3.0
     */
    public fun of(sample: RatioSample): Double? {
        val ratio = sample.errorRatio ?: return null
        return ratio / objective.allowedErrorRatio
    }

    /**
     * Tells whether the burn rate over [sample] exceeds [threshold], comparing the error ratio with
     * `threshold × allowedErrorRatio` as the workbook does.
     *
     * @param sample the events of one window.
     * @param threshold the burn rate to exceed.
     * @return true if it is exceeded, false if not, or null for a sample without events.
     * @since 1.3.0
     */
    public fun exceeds(sample: RatioSample, threshold: Double): Boolean? {
        val ratio = sample.errorRatio ?: return null
        return ratio > threshold * objective.allowedErrorRatio
    }

    /**
     * Checks every window against the samples of its spans.
     *
     * A window fires when the burn rate exceeds its threshold over both its long and its short span. It stays quiet
     * when either span is known not to exceed it, and it is undetermined when neither is known not to but a span has
     * no sample or a sample without events. Only the spans of the windows are looked up in [samples], so the work is
     * bounded by [BurnWindow.MAXIMUM_WINDOWS] whatever [samples] holds.
     *
     * @param samples the events of each span, keyed by the span, such as the sample of the last hour under 1 hour.
     * @return the windows that fire and those that are undetermined.
     * @since 1.3.0
     */
    public fun check(samples: Map<Duration, RatioSample>): BurnCheck {
        val firing = mutableListOf<BurnWindow>()
        val undetermined = mutableListOf<BurnWindow>()
        windows.forEach { window ->
            val isLongBurning = exceedsOver(samples[window.long], window.threshold)
            val isShortBurning = exceedsOver(samples[window.short], window.threshold)
            val isQuiet = isLongBurning == false || isShortBurning == false
            if (isLongBurning == true && isShortBurning == true) firing += window
            if (!isQuiet && (isLongBurning == null || isShortBurning == null)) undetermined += window
        }
        return BurnCheck(firing = firing, undetermined = undetermined)
    }

    private fun exceedsOver(sample: RatioSample?, threshold: Double): Boolean? =
        sample?.let { present -> exceeds(present, threshold) }

    /**
     * Tells whether [other] is a burn rate of the same objective over the same windows.
     *
     * @param other the object to compare with.
     * @return true if [other] is an equal burn rate.
     * @since 1.3.0
     */
    override fun equals(other: Any?): Boolean {
        if (other !is BurnRate) return false
        return objective == other.objective && windows == other.windows
    }

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 1.3.0
     */
    override fun hashCode(): Int = HASH_FACTOR * objective.hashCode() + windows.hashCode()

    /**
     * Shows the burn rate, such as `BurnRate(Availability(0.999), [BurnWindow(1h/5m above 14.4)])`.
     *
     * @return the burn rate as text.
     * @since 1.3.0
     */
    override fun toString(): String = "BurnRate($objective, $windows)"
}
