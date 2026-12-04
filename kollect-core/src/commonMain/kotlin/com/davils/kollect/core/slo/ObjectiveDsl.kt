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

/**
 * Builds a validated service level objective, such as `objective { target = 0.999 }` for availability or
 * `objective { target = 0.99; threshold = 300.milliseconds }` for latency.
 *
 * @param configure sets the target and, for a latency objective, the threshold.
 * @return the objective.
 * @throws com.davils.kore.core.validation.report.ValidationException if the target is missing, NaN or outside
 *   [Objective.MINIMUM_TARGET] and [Objective.MAXIMUM_TARGET], or the threshold is not positive and finite.
 * @since 1.3.0
 */
public fun objective(configure: ObjectiveBuilder.() -> Unit): Objective {
    val builder = ObjectiveBuilder()
    builder.configure()
    return builder.build()
}
