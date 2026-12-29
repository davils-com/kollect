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

package com.davils.kollect.exposition

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Builds [ExpositionLimits]; every property starts from the limits [expositionLimits] starts from.
 *
 * Before 3.0.0 it was part of `kollect-core`, in the package `com.davils.kollect.core.limit`.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ExpositionLimitsBuilder internal constructor() : ValidatingBuilder<ExpositionLimits>() {
    override val subject: String get() = "exposition limits"

    /**
     * See [ExpositionLimits.maximumBytes].
     *
     * @since 1.0.0
     */
    public var maximumBytes: Int = ExpositionLimits.DEFAULT_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [ExpositionLimits.maximumSeries].
     *
     * @since 1.0.0
     */
    public var maximumSeries: Int = ExpositionLimits.DEFAULT_SERIES
        set(value) {
            checkOpen()
            field = value
        }

    internal fun from(base: ExpositionLimits) {
        maximumBytes = base.maximumBytes
        maximumSeries = base.maximumSeries
    }

    override fun assemble(): ExpositionLimits = ExpositionLimits(this)
}

/**
 * Builds validated exposition limits that start from [base] and change what [configure] sets.
 *
 * Before 3.0.0 it was part of `kollect-core`, in the package `com.davils.kollect.core.limit`.
 *
 * @param base the limits every property starts from; [ExpositionLimits.Default] by default.
 * @param configure sets the limits that differ from [base].
 * @return the limits.
 * @throws com.davils.kore.core.validation.report.ValidationException if a limit is below 1 or above its hard ceiling.
 * @since 1.0.0
 */
public fun expositionLimits(
    base: ExpositionLimits = ExpositionLimits.Default,
    configure: ExpositionLimitsBuilder.() -> Unit,
): ExpositionLimits {
    val builder = ExpositionLimitsBuilder()
    builder.from(base)
    builder.configure()
    return builder.build()
}
