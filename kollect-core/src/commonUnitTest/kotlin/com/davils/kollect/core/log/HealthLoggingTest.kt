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

package com.davils.kollect.core.log

import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.number
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.fixture.texts
import com.davils.kollect.core.health.Health
import com.davils.kollect.core.health.ReasonCode
import com.davils.kollect.core.health.healthRegistry
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val CHANGED: String = "A status of health changed"
private const val NOT_UP: String = "A member of the health registry is not up"
private const val MEMBER: String = "kollect.health.member"
private const val STATUS: String = "kollect.health.status"
private const val SWITCH: String = "switch"
private const val NOT_UP_EVALUATIONS: Int = 3

private suspend fun evaluateInTurn(logger: RecordingLogger, healths: List<Health>) {
    var health = healths.first()
    val registry = healthRegistry {
        logging = loggingTo(logger)
        indicator(SWITCH) { health }
    }
    healths.forEach { next ->
        health = next
        registry.evaluate()
    }
}

class HealthLoggingTest : FunSpec({
    coroutineTestScope = true

    test("a health registry writes its build and every evaluation to the child health") {
        val logger = RecordingLogger()
        val registry = healthRegistry {
            logging = loggingTo(logger)
            indicator(SWITCH) { Health.Up }
        }
        registry.evaluate()
        logger.lines shouldContainExactly listOf(
            "Debug kollect.health: A health registry was built",
            "Debug kollect.health: A health registry evaluated its members",
        )
        logger.single("A health registry was built").number("kollect.health.members") shouldBe 1L
        val evaluated = logger.single("A health registry evaluated its members")
        evaluated.text(STATUS) shouldBe "Up"
        evaluated.number("kollect.health.members") shouldBe 1L
        registry.loggingFailures shouldBe 0L
    }

    test("a change of status is written at the level of the new status, once per change") {
        val logger = RecordingLogger()
        val degraded = Health.degraded(ReasonCode.Reported)
        evaluateInTurn(logger, listOf(Health.Up, degraded, degraded, Health.down(), Health.Up))
        val changes = logger.of(CHANGED)
        changes.map { record -> record.level } shouldContainExactly listOf(
            LogLevel.Warn,
            LogLevel.Warn,
            LogLevel.Error,
            LogLevel.Error,
            LogLevel.Info,
            LogLevel.Info,
        )
        changes.first().text(MEMBER) shouldBe SWITCH
        changes.first().text("kollect.health.previous_status") shouldBe "Up"
        changes.first().text(STATUS) shouldBe "Degraded"
        changes[1].text(MEMBER).shouldBeNull()
        val notUp = logger.of(NOT_UP)
        notUp.size shouldBe NOT_UP_EVALUATIONS
        notUp.first().texts("kollect.health.reasons") shouldContainExactly listOf("Reported")
    }

    test("a failing or slow indicator is a warning") {
        val logger = RecordingLogger()
        val registry = healthRegistry {
            logging = loggingTo(logger)
            indicator("failing") { error("broken") }
            indicator("slow", timeout = 1.seconds) {
                delay(1.minutes)
                Health.Up
            }
        }
        registry.evaluate()
        val failed = logger.single("A health indicator failed")
        failed.level shouldBe LogLevel.Warn
        failed.text(MEMBER) shouldBe "failing"
        failed.text("error.type") shouldBe "IllegalStateException"
        val slow = logger.single("A health indicator did not answer in time")
        slow.level shouldBe LogLevel.Warn
        slow.text(MEMBER) shouldBe "slow"
    }

    test("a health registry without a logger writes nothing") {
        val logger = RecordingLogger(threshold = LogLevel.Off)
        healthRegistry {
            logging = loggingTo(logger)
            indicator(SWITCH) { Health.down() }
        }.evaluate()
        logger.records.size shouldBe 0
    }
})
