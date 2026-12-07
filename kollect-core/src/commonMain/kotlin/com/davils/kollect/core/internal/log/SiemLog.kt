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

import com.davils.kollect.core.exposition.ExpositionResult
import com.davils.kollect.core.exposition.RefusedFamily
import com.davils.kollect.core.siem.SiemFormat
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.record.LogValue

private const val WRITTEN: String = "SIEM records were written"
private const val FAMILIES_REFUSED: String = "SIEM records left out families they could not write"
private const val REFUSED: String = "SIEM records were refused because they exceed a limit"
private const val MAXIMUM_NAMES: Int = 8

internal class SiemLog(val writer: LogWriter) {
    private val siem: Logger = writer.child("siem")

    fun wrote(format: SiemFormat, result: ExpositionResult) = when (result) {
        is ExpositionResult.Written -> written(format, result)
        is ExpositionResult.Refused -> refused(format, result.limit)
    }

    private fun written(format: SiemFormat, result: ExpositionResult.Written) {
        val report = result.report
        writer.write(siem, LogLevel.Debug) {
            field(name = SIEM_FORMAT_KEY, value = format.name)
            field(name = FAMILIES_KEY, value = report.families)
            field(name = RECORDS_KEY, value = report.series)
            field(name = BYTES_KEY, value = result.payload.size)
            field(name = COUNT_KEY, value = report.refused.size)
            WRITTEN
        }
        if (report.refused.isEmpty() || !writer.isEnabled(siem, LogLevel.Warn)) return
        val shown = report.refused.filterNot { family -> writer.isSilenced(family.name.value) }
        if (shown.isNotEmpty()) refusedFamilies(shown)
    }

    private fun refusedFamilies(refused: List<RefusedFamily>) {
        val problems = refused.groupingBy { family -> family.problem }.eachCount()
        val names = refused.take(MAXIMUM_NAMES).map { family -> LogValue.Text(family.name.value) }
        writer.write(siem, LogLevel.Warn) {
            field(name = COUNT_KEY, value = refused.size)
            counts(PROBLEMS_KEY, problems.mapValues { (_, count) -> count.toLong() })
            field(name = REFUSED_FAMILIES_KEY, value = LogValue.Items(names))
            FAMILIES_REFUSED
        }
    }

    private fun refused(format: SiemFormat, limit: String) {
        writer.write(siem, LogLevel.Warn) {
            field(name = SIEM_FORMAT_KEY, value = format.name)
            field(name = LIMIT_KEY, value = limit)
            REFUSED
        }
    }
}
