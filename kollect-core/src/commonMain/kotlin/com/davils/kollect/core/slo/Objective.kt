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

import com.davils.kollect.core.MetricViolationCodes
import com.davils.kollect.core.internal.text.Decimals
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.core.validation.validateOrThrow
import kotlin.math.round
import kotlin.reflect.KProperty
import kotlin.time.Duration

private const val SUBJECT: String = "objective"
private const val HASH_FACTOR: Int = 31
private const val RATIO_SCALE: Double = 1e12

/**
 * A service level objective: the share of events that must be good, the [target].
 *
 * An [Availability] objective counts a request as good when it succeeds; a [Latency] objective counts it as good when
 * it finishes within its threshold, so its target is the percentile the threshold applies to. An objective is built
 * with [objective], immutable and safe to share between threads.
 *
 * @since 1.3.0
 */
public sealed interface Objective : Validatable {
    /**
     * The share of good events the objective demands, within [MINIMUM_TARGET] and [MAXIMUM_TARGET].
     *
     * @since 1.3.0
     */
    public val target: Double

    /**
     * The share of bad events the objective allows, `1 - target`, rounded to twelve decimal places so that a decimal
     * target such as 0.999 allows exactly 0.001.
     *
     * @since 1.3.0
     */
    public val allowedErrorRatio: Double

    /**
     * An objective of availability: [target] of all requests succeed.
     *
     * @since 1.3.0
     */
    public class Availability internal constructor(override val target: Double) : Objective {
        override val allowedErrorRatio: Double = allowedErrorsOf(target)

        init {
            validateOrThrow(SUBJECT)
        }

        /**
         * Checks that the target lies within [MINIMUM_TARGET] and [MAXIMUM_TARGET].
         *
         * @receiver the validation that collects the violations.
         * @since 1.3.0
         */
        override fun ValidationScope.validate() {
            targetWithinRange(::target, target)
        }

        /**
         * Tells whether [other] is an availability objective with the same target.
         *
         * @param other the object to compare with.
         * @return true if [other] is an equal objective.
         * @since 1.3.0
         */
        override fun equals(other: Any?): Boolean {
            if (other !is Availability) return false
            return target.equals(other.target)
        }

        /**
         * Returns a hash consistent with [equals].
         *
         * @return the hash.
         * @since 1.3.0
         */
        override fun hashCode(): Int = target.hashCode()

        /**
         * Shows the objective, such as `Availability(0.999)`.
         *
         * @return the objective as text.
         * @since 1.3.0
         */
        override fun toString(): String = "Availability(${Decimals.text(target)})"
    }

    /**
     * An objective of latency: [target] of all requests finish within [threshold], so the [target] percentile of the
     * latency stays at or below [threshold].
     *
     * @property threshold the longest a good request takes, positive and finite.
     * @property target the share of requests that finish within [threshold], the percentile.
     * @since 1.3.0
     */
    public class Latency internal constructor(
        public val threshold: Duration,
        override val target: Double,
    ) : Objective {
        override val allowedErrorRatio: Double = allowedErrorsOf(target)

        init {
            validateOrThrow(SUBJECT)
        }

        /**
         * Checks that the threshold is positive and finite and that the target lies within [MINIMUM_TARGET] and
         * [MAXIMUM_TARGET].
         *
         * @receiver the validation that collects the violations.
         * @since 1.3.0
         */
        override fun ValidationScope.validate() {
            val isFinitePositive = threshold.isPositive() && threshold.isFinite()
            if (!isFinitePositive) {
                fail(::threshold, "must be positive and finite, but was $threshold", MetricViolationCodes.NOT_POSITIVE)
            }
            targetWithinRange(::target, target)
        }

        /**
         * Tells whether [other] is a latency objective with the same threshold and target.
         *
         * @param other the object to compare with.
         * @return true if [other] is an equal objective.
         * @since 1.3.0
         */
        override fun equals(other: Any?): Boolean {
            if (other !is Latency) return false
            return threshold == other.threshold && target.equals(other.target)
        }

        /**
         * Returns a hash consistent with [equals].
         *
         * @return the hash.
         * @since 1.3.0
         */
        override fun hashCode(): Int = HASH_FACTOR * threshold.hashCode() + target.hashCode()

        /**
         * Shows the objective, such as `Latency(300ms at 0.99)`.
         *
         * @return the objective as text.
         * @since 1.3.0
         */
        override fun toString(): String = "Latency($threshold at ${Decimals.text(target)})"
    }

    /**
     * The range of every target.
     *
     * @since 1.3.0
     */
    public companion object {
        /**
         * The lowest target of an objective: 0.9, one nine.
         *
         * @since 1.3.0
         */
        public const val MINIMUM_TARGET: Double = 0.9

        /**
         * The highest target of an objective: 0.99999, five nines.
         *
         * @since 1.3.0
         */
        public const val MAXIMUM_TARGET: Double = 0.99999
    }
}

private fun allowedErrorsOf(target: Double): Double = round((1.0 - target) * RATIO_SCALE) / RATIO_SCALE

private fun ValidationScope.targetWithinRange(property: KProperty<*>, target: Double) {
    val isWithin = target >= Objective.MINIMUM_TARGET && target <= Objective.MAXIMUM_TARGET
    if (isWithin) return
    val range = "${Decimals.text(Objective.MINIMUM_TARGET)}..${Decimals.text(Objective.MAXIMUM_TARGET)}"
    fail(property, "must lie within $range, but was ${Decimals.text(target)}", MetricViolationCodes.OUT_OF_RANGE)
}
