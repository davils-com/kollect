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

private const val HASH_FACTOR: Int = 31

/**
 * The outcome of [BurnRate.check]: the windows that fire and the windows that could not be decided.
 *
 * A window in neither list is quiet. A caller that must fail closed treats an undetermined window like a firing one.
 * The outcome is immutable and safe to share between threads.
 *
 * @since 1.3.0
 */
public class BurnCheck internal constructor(firing: List<BurnWindow>, undetermined: List<BurnWindow>) {
    /**
     * The windows whose burn rate exceeds their threshold over both spans, in the order of the burn rate.
     *
     * @since 1.3.0
     */
    public val firing: List<BurnWindow> = firing.immutableList()

    /**
     * The windows that lack a sample, or a sample with events, to decide, in the order of the burn rate.
     *
     * @since 1.3.0
     */
    public val undetermined: List<BurnWindow> = undetermined.immutableList()

    /**
     * Tells whether at least one window fires.
     *
     * @since 1.3.0
     */
    public val isFiring: Boolean get() = firing.isNotEmpty()

    /**
     * Tells whether [other] is an outcome with the same firing and undetermined windows.
     *
     * @param other the object to compare with.
     * @return true if [other] is an equal outcome.
     * @since 1.3.0
     */
    override fun equals(other: Any?): Boolean {
        if (other !is BurnCheck) return false
        return firing == other.firing && undetermined == other.undetermined
    }

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 1.3.0
     */
    override fun hashCode(): Int = HASH_FACTOR * firing.hashCode() + undetermined.hashCode()

    /**
     * Shows the outcome, such as `BurnCheck(firing=[BurnWindow(1h/5m above 14.4)], undetermined=[])`.
     *
     * @return the outcome as text.
     * @since 1.3.0
     */
    override fun toString(): String = "BurnCheck(firing=$firing, undetermined=$undetermined)"
}
