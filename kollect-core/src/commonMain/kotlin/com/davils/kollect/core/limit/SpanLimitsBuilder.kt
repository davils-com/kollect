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

package com.davils.kollect.core.limit

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder

/**
 * Builds [SpanLimits]; every property starts from the limits [spanLimits] starts from.
 *
 * @since 3.1.0
 */
@DavilsDsl
public class SpanLimitsBuilder internal constructor() : ValidatingBuilder<SpanLimits>() {
    override val subject: String get() = "span limits"

    /**
     * See [SpanLimits.maximumAttributes].
     *
     * @since 3.1.0
     */
    public var maximumAttributes: Int = SpanLimits.DEFAULT_ATTRIBUTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanLimits.maximumEvents].
     *
     * @since 3.1.0
     */
    public var maximumEvents: Int = SpanLimits.DEFAULT_EVENTS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanLimits.maximumAttributesPerEvent].
     *
     * @since 3.1.0
     */
    public var maximumAttributesPerEvent: Int = SpanLimits.DEFAULT_ATTRIBUTES_PER_EVENT
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanLimits.maximumNameLength].
     *
     * @since 3.1.0
     */
    public var maximumNameLength: Int = SpanLimits.DEFAULT_NAME_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanLimits.maximumValueLength].
     *
     * @since 3.1.0
     */
    public var maximumValueLength: Int = SpanLimits.DEFAULT_VALUE_LENGTH
        set(value) {
            checkOpen()
            field = value
        }

    internal fun from(base: SpanLimits) {
        maximumAttributes = base.maximumAttributes
        maximumEvents = base.maximumEvents
        maximumAttributesPerEvent = base.maximumAttributesPerEvent
        maximumNameLength = base.maximumNameLength
        maximumValueLength = base.maximumValueLength
    }

    override fun assemble(): SpanLimits = SpanLimits(this)
}
