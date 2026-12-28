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

import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.otlp.export.DropReason
import com.davils.kollect.otlp.fixture.DisabledLogger
import com.davils.kollect.otlp.fixture.loggingTo
import com.davils.kollect.otlp.internal.export.ExportSignal
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.lang.management.ManagementFactory
import kotlin.time.Duration.Companion.milliseconds
import com.sun.management.ThreadMXBean as AllocationBean

private const val WARM_UP: Int = 20_000
private const val CALLS: Int = 200_000
private const val BUDGET_BYTES: Long = 64L * 1024L
private const val RECORDS_PER_CALL: Long = 6L
private const val POINTS: Long = 10L

private fun allocatedBy(run: (Int) -> Unit): Long {
    val bean = ManagementFactory.getThreadMXBean() as AllocationBean
    val thread = Thread.currentThread().threadId()
    run(WARM_UP)
    val before = bean.getThreadAllocatedBytes(thread)
    run(CALLS)
    return bean.getThreadAllocatedBytes(thread) - before
}

class LoggingCostTest : FunSpec({
    test("a disabled level costs one level check per record and allocates nothing") {
        val logger = DisabledLogger()
        val writer = LogWriter(loggingTo(logger))
        val export = ExportLog(writer, ExportSignal.Metrics)
        val ingest = IngestLog(writer)
        val cause = IllegalStateException("failed")
        val tick = 1.milliseconds
        val run = { calls: Int ->
            repeat(calls) { attempt ->
                export.exported(points = POINTS, requests = 1)
                export.delivered(points = POINTS, rejectedPoints = 0L)
                export.retrying(attempt = attempt, delay = tick)
                export.transportFailed(transport = cause, attempt = attempt, cause = cause)
                export.dropped(points = POINTS, reason = DropReason.Superseded)
                ingest.expired(1L)
            }
        }
        val allocated = allocatedBy { calls ->
            logger.checks = 0L
            run(calls)
        }
        logger.checks shouldBe CALLS * RECORDS_PER_CALL
        allocated shouldBeLessThan BUDGET_BYTES
        writer.failureCount shouldBe 0L
    }
})
