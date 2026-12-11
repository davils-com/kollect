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

package com.davils.kollect.exposition.internal

import com.davils.kollect.core.internal.log.COUNT_KEY
import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.core.internal.log.counts
import com.davils.kollect.exposition.RefusedFamily
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.record.LogEventBuilder
import com.davils.kore.kheck.record.LogValue

private const val MAXIMUM_NAMES: Int = 8

/**
 * Leaves out the refused families whose records the settings silence. Internal to the kollect modules: it may change in
 * any release.
 *
 * @param refused the refused families.
 * @return the families to log.
 * @since 3.0.0
 */
@DavilsInternal
public fun LogWriter.shownFamilies(refused: List<RefusedFamily>): List<RefusedFamily> =
    refused.filterNot { family -> isSilenced(family.name.value) }

/**
 * Writes the count of refused families, their count per problem and the first eight names. Internal to the kollect
 * modules: it may change in any release.
 *
 * @param refused the refused families to log.
 * @since 3.0.0
 */
@DavilsInternal
public fun LogEventBuilder.refusedFamilyFields(refused: List<RefusedFamily>) {
    val problems = refused.groupingBy { family -> family.problem }.eachCount()
    val names = refused.take(MAXIMUM_NAMES).map { family -> LogValue.Text(family.name.value) }
    field(name = COUNT_KEY, value = refused.size)
    counts(PROBLEMS_KEY, problems.mapValues { (_, count) -> count.toLong() })
    field(name = REFUSED_FAMILIES_KEY, value = LogValue.Items(names))
}
