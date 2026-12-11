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

private const val HASH_FACTOR: Int = 31

/**
 * The error budget of an [objective] over the events of [sample]: how many bad events the objective allows and how
 * much of that allowance is left.
 *
 * A sample without events has spent nothing, so its whole budget remains. The budget is immutable and safe to share
 * between threads; it reads no clock, the sample covers whatever window the caller chose.
 *
 * @property objective the objective whose budget this is.
 * @property sample the events the budget is spent on.
 * @since 1.3.0
 */
public class ErrorBudget(public val objective: Objective, public val sample: RatioSample) {
    /**
     * The share of bad events the objective allows, [Objective.allowedErrorRatio].
     *
     * @since 1.3.0
     */
    public val allowedErrorRatio: Double get() = objective.allowedErrorRatio

    /**
     * How many bad events the objective allows among the events of the sample, `allowedErrorRatio × total`.
     *
     * @since 1.3.0
     */
    public val allowedErrors: Double get() = allowedErrorRatio * sample.total.toDouble()

    /**
     * The share of the budget spent, `errorRatio / allowedErrorRatio`: 0 without bad events, 1 when the budget is
     * spent exactly and more when it is overspent.
     *
     * @since 1.3.0
     */
    public val consumed: Double get() = (sample.errorRatio ?: 0.0) / allowedErrorRatio

    /**
     * The share of the budget left, `1 - consumed`: 1 without bad events and negative when it is overspent.
     *
     * @since 1.3.0
     */
    public val remaining: Double get() = 1.0 - consumed

    /**
     * Tells whether the budget is spent, so that no further bad event is allowed: [consumed] is at least 1.
     *
     * @since 1.3.0
     */
    public val isExhausted: Boolean get() = consumed >= 1.0

    /**
     * Tells whether [other] is the budget of the same objective over the same sample.
     *
     * @param other the object to compare with.
     * @return true if [other] is an equal budget.
     * @since 1.3.0
     */
    override fun equals(other: Any?): Boolean {
        if (other !is ErrorBudget) return false
        return objective == other.objective && sample == other.sample
    }

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 1.3.0
     */
    override fun hashCode(): Int = HASH_FACTOR * objective.hashCode() + sample.hashCode()

    /**
     * Shows the budget, such as `ErrorBudget(Availability(0.999), RatioSample(999/1000), remaining=0)`.
     *
     * @return the budget as text.
     * @since 1.3.0
     */
    override fun toString(): String = "ErrorBudget($objective, $sample, remaining=${Decimals.text(remaining)})"
}
