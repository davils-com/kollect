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

package com.davils.kollect.core.internal.limit

import com.davils.kore.core.annotation.DavilsInternal
import kotlin.reflect.KProperty0

/**
 * A count limit of a limits class with its hard ceiling. Internal to the kollect modules: it may change in any release.
 *
 * @property property the property of the limits class, whose name appears in a violation.
 * @property value the configured limit.
 * @property ceiling the hard ceiling the limit must not exceed.
 * @since 3.0.0
 */
@DavilsInternal
public class Bound(public val property: KProperty0<*>, public val value: Long, public val ceiling: Long) {
    /**
     * Creates the bound of an [Int] limit.
     *
     * @param property the property of the limits class.
     * @param value the configured limit.
     * @param ceiling the hard ceiling.
     * @since 3.0.0
     */
    public constructor(
        property: KProperty0<*>,
        value: Int,
        ceiling: Int,
    ) : this(property = property, value = value.toLong(), ceiling = ceiling.toLong())
}
