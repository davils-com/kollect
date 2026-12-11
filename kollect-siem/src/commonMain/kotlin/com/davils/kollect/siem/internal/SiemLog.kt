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

import com.davils.kollect.core.internal.log.BYTES_KEY
import com.davils.kollect.core.internal.log.COUNT_KEY
import com.davils.kollect.core.internal.log.FAMILIES_KEY
import com.davils.kollect.core.internal.log.LIMIT_KEY
import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.exposition.ExpositionResult
import com.davils.kollect.exposition.RefusedFamily
import com.davils.kollect.exposition.internal.refusedFamilyFields
import com.davils.kollect.exposition.internal.shownFamilies
import com.davils.kollect.siem.SiemFormat
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val WRITTEN: String = "SIEM records were written"
private const val FAMILIES_REFUSED: String = "SIEM records left out families they could not write"
private const val REFUSED: String = "SIEM records were refused because they exceed a limit"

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
        val shown = writer.shownFamilies(report.refused)
        if (shown.isNotEmpty()) refusedFamilies(shown)
    }

    private fun refusedFamilies(refused: List<RefusedFamily>) {
        writer.write(siem, LogLevel.Warn) {
            refusedFamilyFields(refused)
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
