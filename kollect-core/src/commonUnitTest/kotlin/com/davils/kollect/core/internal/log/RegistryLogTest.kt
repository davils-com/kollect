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

package com.davils.kollect.core.internal.log

import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.number
import com.davils.kollect.core.name.MetricName
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

private const val EXTRA: Int = 3
private const val COUNT: String = "kollect.count"
private const val FIRST_TOTAL: Long = 2L
private const val SECOND_TOTAL: Long = 5L
private const val EVENTS_REJECTED: String = "The registry could not publish events"

class RegistryLogTest : FunSpec({
    test("records beyond the pending limit are counted in one warning") {
        val logger = RecordingLogger()
        val log = RegistryLog(LogWriter(loggingTo(logger)))
        val name = MetricName.of("app.requests")
        repeat(MAXIMUM_PENDING + EXTRA) { log.removed(name) }
        log.flush()
        logger.of("A family was removed").size shouldBe MAXIMUM_PENDING
        val lost = logger.single("The registry left out log records it could not keep")
        lost.level shouldBe LogLevel.Warn
        lost.number(COUNT) shouldBe EXTRA.toLong()
        log.flush()
        logger.records.size shouldBe MAXIMUM_PENDING + 1
    }

    test("rejected events are written as the growth since the last snapshot") {
        val logger = RecordingLogger()
        val log = RegistryLog(LogWriter(loggingTo(logger)))
        log.eventsRejected(FIRST_TOTAL)
        log.eventsRejected(FIRST_TOTAL)
        log.eventsRejected(SECOND_TOTAL)
        logger.of(EVENTS_REJECTED).map { record -> record.number(COUNT) } shouldContainExactly
            listOf(FIRST_TOTAL, SECOND_TOTAL - FIRST_TOTAL)
        logger.of(EVENTS_REJECTED).forEach { record -> record.level shouldBe LogLevel.Warn }
    }

    test("a stale total from a concurrent snapshot never moves the baseline back") {
        val logger = RecordingLogger()
        val log = RegistryLog(LogWriter(loggingTo(logger)))
        log.eventsRejected(SECOND_TOTAL)
        log.eventsRejected(FIRST_TOTAL)
        log.eventsRejected(SECOND_TOTAL)
        logger.of(EVENTS_REJECTED).map { record -> record.number(COUNT) } shouldContainExactly
            listOf(SECOND_TOTAL)
    }
})
