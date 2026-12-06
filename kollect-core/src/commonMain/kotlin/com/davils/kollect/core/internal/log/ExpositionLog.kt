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

package com.davils.kollect.core.internal.log

import com.davils.kollect.core.exposition.ExpositionFormat
import com.davils.kollect.core.exposition.ExpositionResult
import com.davils.kollect.core.exposition.RefusedFamily
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.record.LogValue

private const val WRITTEN: String = "An exposition was written"
private const val FAMILIES_REFUSED: String = "An exposition left out families it could not write"
private const val REFUSED: String = "An exposition was refused because it exceeds a limit"
private const val MAXIMUM_NAMES: Int = 8

internal class ExpositionLog(val writer: LogWriter) {
    private val exposition: Logger = writer.child("exposition")

    fun wrote(format: ExpositionFormat, result: ExpositionResult) = when (result) {
        is ExpositionResult.Written -> written(format, result)
        is ExpositionResult.Refused -> refused(format, result.limit)
    }

    private fun written(format: ExpositionFormat, result: ExpositionResult.Written) {
        val report = result.report
        writer.write(exposition, LogLevel.Debug) {
            field(name = FORMAT_KEY, value = format.name)
            field(name = FAMILIES_KEY, value = report.families)
            field(name = SERIES_KEY, value = report.series)
            field(name = BYTES_KEY, value = result.payload.size)
            field(name = COUNT_KEY, value = report.refused.size)
            WRITTEN
        }
        if (report.refused.isEmpty() || !writer.isEnabled(exposition, LogLevel.Warn)) return
        val shown = report.refused.filterNot { family -> writer.isSilenced(family.name.value) }
        if (shown.isNotEmpty()) refusedFamilies(shown)
    }

    private fun refusedFamilies(refused: List<RefusedFamily>) {
        val problems = refused.groupingBy { family -> family.problem }.eachCount()
        val names = refused.take(MAXIMUM_NAMES).map { family -> LogValue.Text(family.name.value) }
        writer.write(exposition, LogLevel.Warn) {
            field(name = COUNT_KEY, value = refused.size)
            counts(PROBLEMS_KEY, problems.mapValues { (_, count) -> count.toLong() })
            field(name = REFUSED_FAMILIES_KEY, value = LogValue.Items(names))
            FAMILIES_REFUSED
        }
    }

    private fun refused(format: ExpositionFormat, limit: String) {
        writer.write(exposition, LogLevel.Warn) {
            field(name = FORMAT_KEY, value = format.name)
            field(name = LIMIT_KEY, value = limit)
            REFUSED
        }
    }
}
