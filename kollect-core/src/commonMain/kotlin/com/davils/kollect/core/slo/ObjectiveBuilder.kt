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

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration

/**
 * Builds an [Objective]: an [Objective.Availability] without a [threshold] and an [Objective.Latency] with one.
 *
 * A builder is not thread-safe; it is configured and evaluated once, by one thread.
 *
 * @since 1.3.0
 */
@DavilsDsl
public class ObjectiveBuilder internal constructor() : ValidatingBuilder<Objective>() {
    override val subject: String get() = "objective"

    /**
     * The share of good events, within [Objective.MINIMUM_TARGET] and [Objective.MAXIMUM_TARGET]; required, so
     * NaN until it is set. For a latency objective it is the percentile, such as 0.99 for the 99th.
     *
     * @since 1.3.0
     */
    public var target: Double = Double.NaN
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * The longest a good request takes, positive and finite, which makes the objective a latency objective; null by
     * default, for an availability objective.
     *
     * @since 1.3.0
     */
    public var threshold: Duration? = null
        set(value) {
            checkOpen()
            field = value
        }

    override fun assemble(): Objective {
        val latency = threshold ?: return Objective.Availability(target)
        return Objective.Latency(threshold = latency, target = target)
    }
}
