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

package com.davils.kollect.siem.internal

import com.davils.kollect.core.internal.text.TextRules
import com.davils.kore.core.annotation.DavilsInternal

internal const val LINE_SEPARATOR: Char = '\u2028'
internal const val PARAGRAPH_SEPARATOR: Char = '\u2029'

internal object SiemText {
    fun isWritable(text: String): Boolean {
        val hasSeparator = LINE_SEPARATOR in text || PARAGRAPH_SEPARATOR in text
        return !hasSeparator && TextRules.firstInvalidIndex(text) < 0
    }
}
