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

package com.davils.kollect.exposition.fixture

import com.davils.kollect.core.snapshot.FamilySnapshot
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kollect.exposition.ExpositionFormat
import com.davils.kollect.exposition.ExpositionResult
import com.davils.kollect.exposition.exposition
import com.davils.kore.core.annotation.DavilsInternal

internal val MetricsSnapshot.userFamilies: List<FamilySnapshot>
    get() = families.filterNot { family ->
        family.descriptor.name.value
            .startsWith("kollect.")
    }

internal fun MetricsSnapshot.text(format: ExpositionFormat = ExpositionFormat.PrometheusText): String {
    val result = exposition().write(format, this) as ExpositionResult.Written
    return result.payload.copyBytes().decodeToString()
}

internal fun MetricsSnapshot.withoutOwnFamilies(): MetricsSnapshot = MetricsSnapshot(
    timestamp,
    userFamilies,
    unreadable,
)
