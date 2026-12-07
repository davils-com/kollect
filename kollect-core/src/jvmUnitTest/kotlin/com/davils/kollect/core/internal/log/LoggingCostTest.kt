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

import com.davils.kollect.core.Payload
import com.davils.kollect.core.export.DropReason
import com.davils.kollect.core.exposition.ExpositionReport
import com.davils.kollect.core.exposition.ExpositionResult
import com.davils.kollect.core.fixture.DisabledLogger
import com.davils.kollect.core.fixture.counterOf
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.testRegistry
import com.davils.kollect.core.siem.SiemFormat
import com.davils.kollect.core.snapshot.MetricsSnapshot
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.lang.management.ManagementFactory
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import com.sun.management.ThreadMXBean as AllocationBean

private const val WARM_UP: Int = 20_000
private const val CALLS: Int = 200_000
private const val BUDGET_BYTES: Long = 64L * 1024L
private const val RECORDS_PER_CALL: Long = 12L
private const val POINTS: Long = 10L
private const val SERIES: Int = 3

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
        val registry = RegistryLog(writer)
        val binders = BinderLog(writer)
        val export = ExportLog(writer)
        val health = HealthLog(writer)
        val ingest = IngestLog(writer)
        val siem = SiemLog(writer)
        val payload = Payload(ByteArray(0), "text/plain")
        val written = ExpositionResult.Written(payload, ExpositionReport(0, 0, emptyList()))
        val snapshot = MetricsSnapshot(Instant.fromEpochSeconds(0L), emptyList())
        val cause = IllegalStateException("failed")
        val tick = 1.milliseconds
        val run = { calls: Int ->
            repeat(calls) { attempt ->
                binders.jobEnded(monitor = "imports", outcome = "completed")
                binders.refused("io")
                binders.spanFailed(span = cause, cause = cause)
                export.exported(points = POINTS, requests = 1)
                export.delivered(points = POINTS, rejectedPoints = 0L)
                export.retrying(attempt = attempt, delay = tick)
                export.transportFailed(transport = cause, attempt = attempt, cause = cause)
                export.dropped(points = POINTS, reason = DropReason.Superseded)
                registry.snapshot(snapshot, SERIES)
                health.indicatorTimedOut(path = "db", timeout = tick)
                ingest.expired(1L)
                siem.wrote(SiemFormat.Ecs, written)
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

    test("recording into a registry with a logger never asks the logger") {
        val logger = DisabledLogger()
        val registry = testRegistry { logging = loggingTo(logger) }
        val counter = registry.counterOf("app.requests", "method").with("GET")
        val allocated = allocatedBy { calls ->
            logger.checks = 0L
            repeat(calls) { counter.increment() }
        }
        logger.checks shouldBe 0L
        allocated shouldBeLessThan BUDGET_BYTES
    }
})
