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

import com.davils.kollect.core.Payload
import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.exposition.ExpositionReport
import com.davils.kollect.exposition.ExpositionResult
import com.davils.kollect.siem.SiemFormat
import com.davils.kollect.siem.fixture.DisabledLogger
import com.davils.kollect.siem.fixture.loggingTo
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.shouldBe
import java.lang.management.ManagementFactory
import com.sun.management.ThreadMXBean as AllocationBean

private const val WARM_UP: Int = 20_000
private const val CALLS: Int = 200_000
private const val BUDGET_BYTES: Long = 64L * 1024L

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
        val siem = SiemLog(writer)
        val payload = Payload(ByteArray(0), "text/plain")
        val written = ExpositionResult.Written(payload, ExpositionReport(0, 0, emptyList()))
        val allocated = allocatedBy { calls ->
            logger.checks = 0L
            repeat(calls) { siem.wrote(SiemFormat.Ecs, written) }
        }
        logger.checks shouldBe CALLS.toLong()
        allocated shouldBeLessThan BUDGET_BYTES
        writer.failureCount shouldBe 0L
    }
})
