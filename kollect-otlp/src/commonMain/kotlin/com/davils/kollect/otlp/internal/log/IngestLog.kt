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

package com.davils.kollect.otlp.internal.log

import com.davils.kollect.core.internal.log.BYTES_KEY
import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.core.internal.log.METRIC_NAME_KEY
import com.davils.kollect.core.internal.log.REASON_KEY
import com.davils.kollect.core.internal.log.REJECTIONS_KEY
import com.davils.kollect.core.internal.log.counts
import com.davils.kollect.otlp.IngestVerdict
import com.davils.kollect.otlp.Source
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.record.LogEventBuilder

private const val CREATED: String = "An ingestion was created"
private const val ACCEPTED: String = "An ingestion accepted a request"
private const val PARTIALLY_ACCEPTED: String = "An ingestion accepted a request and rejected some of its points"
private const val REFUSED: String = "An ingestion refused a request"
private const val FORGOT: String = "An ingestion forgot a source"
private const val EXPIRED: String = "An ingestion dropped sources that no longer hold series"

internal class IngestLog(val writer: LogWriter) {
    private val ingest: Logger = writer.child("ingest")

    fun created(rules: Int, anyPrefix: String?) {
        writer.write(ingest, LogLevel.Debug) {
            field(name = RULES_KEY, value = rules)
            field(name = METRIC_NAME_KEY, value = anyPrefix)
            CREATED
        }
    }

    fun ingested(request: IngestRequest) {
        val verdict = request.verdict
        writer.write(ingest, levelOf(verdict)) {
            field(name = VERDICT_KEY, value = verdict.name)
            field(name = STATUS_CODE_KEY, value = verdict.statusCode)
            field(name = BYTES_KEY, value = request.bytes)
            field(name = ACCEPTED_KEY, value = request.accepted)
            if (request.rejected.isNotEmpty()) counts(REJECTIONS_KEY, request.rejected)
            request.reason?.let { reason -> field(name = REASON_KEY, value = reason) }
            source(request.source)
            messageOf(verdict)
        }
    }

    fun forgot(source: Source) {
        writer.write(ingest, LogLevel.Info) {
            source(source)
            FORGOT
        }
    }

    fun expired(count: Long) {
        if (count <= 0L) return
        writer.write(ingest, LogLevel.Info) {
            field(name = SOURCES_KEY, value = count)
            EXPIRED
        }
    }

    private fun LogEventBuilder.source(source: Source) {
        if (writer.settings.areSourcesLogged) field(name = SOURCE_KEY, value = source.id)
    }

    private fun levelOf(verdict: IngestVerdict): LogLevel = when (verdict) {
        IngestVerdict.Accepted -> LogLevel.Debug

        IngestVerdict.PartiallyAccepted,
        IngestVerdict.Malformed,
        IngestVerdict.TooLarge,
        IngestVerdict.UnsupportedContent,
        IngestVerdict.Throttled,
        -> LogLevel.Warn
    }

    private fun messageOf(verdict: IngestVerdict): String = when (verdict) {
        IngestVerdict.Accepted -> ACCEPTED

        IngestVerdict.PartiallyAccepted -> PARTIALLY_ACCEPTED

        IngestVerdict.Malformed,
        IngestVerdict.TooLarge,
        IngestVerdict.UnsupportedContent,
        IngestVerdict.Throttled,
        -> REFUSED
    }
}
