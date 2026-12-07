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

import kotlin.time.Instant

private const val WHOLE_SECOND_SUFFIX: String = "Z"
private const val ZERO_MILLISECONDS_SUFFIX: String = ".000Z"

internal object SiemTimestamps {
    fun iso(at: Instant): String {
        val truncated = Instant.fromEpochMilliseconds(at.toEpochMilliseconds()).toString()
        if (truncated.contains('.')) return truncated
        return truncated.removeSuffix(WHOLE_SECOND_SUFFIX) + ZERO_MILLISECONDS_SUFFIX
    }
}
