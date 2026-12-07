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

package com.davils.kollect.core.internal.siem

internal sealed interface SiemField {
    val name: String

    data class Text(override val name: String, val value: String) : SiemField

    data class Whole(override val name: String, val value: Long) : SiemField

    data class Decimal(override val name: String, val value: Double) : SiemField

    data class DecimalList(override val name: String, val values: List<Double>) : SiemField

    data class WholeList(override val name: String, val values: List<Long>) : SiemField

    data class Group(override val name: String, val fields: List<SiemField>) : SiemField
}
