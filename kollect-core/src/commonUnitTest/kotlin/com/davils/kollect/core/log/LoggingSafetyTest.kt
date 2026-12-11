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

import com.davils.kollect.core.MetricViolationCodes
import com.davils.kollect.core.fixture.BrokenLogger
import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.checkValue
import com.davils.kollect.core.fixture.counterOf
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.sums
import com.davils.kollect.core.fixture.testRegistry
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.health.Health
import com.davils.kollect.core.health.healthRegistry
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.LoggerName
import com.davils.kore.testing.HostileFragments
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import kotlin.coroutines.cancellation.CancellationException

private const val REQUESTS: String = "app.requests"
private const val BROKEN: String = "broken"
private const val KHECK_PREFIX: String = "kheck.logging"
private const val METRIC_NAME: String = "kollect.metric.name"

private val failures: List<() -> Throwable> = listOf(
    { IllegalStateException(BROKEN) },
    { CancellationException(BROKEN) },
)

private fun builderKeptBeyondItsBlock(): MetricLoggingBuilder? {
    var opened: MetricLoggingBuilder? = null
    metricLogging { opened = this }
    return opened
}

private fun violationOf(configure: MetricLoggingBuilder.() -> Unit): ViolationCode {
    val report = shouldThrow<ValidationException> { metricLogging(configure) }.report
    return report.violations.single().code
}

class LoggingSafetyTest : FunSpec({
    coroutineTestScope = true

    test("the settings hold valid prefixes up to their limit and silence kheck by default") {
        MetricLogging.None.silenced shouldBe setOf(KHECK_PREFIX)
        val full = metricLogging { repeat(MetricLogging.MAXIMUM_SILENCED - 1) { index -> silence("app.p$index") } }
        full.silenced.size shouldBe MetricLogging.MAXIMUM_SILENCED
        violationOf { repeat(MetricLogging.MAXIMUM_SILENCED) { index -> silence("app.p$index") } } shouldBe
            MetricViolationCodes.ABOVE_HARD_LIMIT
        violationOf { silence("not a name") } shouldBe MetricViolationCodes.INVALID_NAME
        metricLogging { unsilence(KHECK_PREFIX) }.silenced shouldBe emptySet()
    }

    test("the settings compare by every part and show no secrets") {
        val logger = RecordingLogger()
        checkValue(
            loggingTo(logger) to loggingTo(logger),
            loggingTo(Logger.None),
            loggingTo(logger) { failures = FailureLogging.Full },
            loggingTo(logger) { areSourcesLogged = true },
            loggingTo(logger) { silence(REQUESTS) },
        )
        loggingTo(logger) { silence(REQUESTS) }.toString() shouldBe
            "MetricLogging(logger=kollect, failures=Type, areSourcesLogged=false, silenced=2)"
        val nameless = object : Logger by logger {
            override val name: LoggerName get() = error(BROKEN)
        }
        loggingTo(nameless).toString() shouldBe
            "MetricLogging(logger=?, failures=Type, areSourcesLogged=false, silenced=1)"
    }

    test("the silenced prefixes cannot be changed once validated") {
        val silenced = metricLogging { silence(REQUESTS) }.silenced
        shouldThrow<UnsupportedOperationException> { (silenced as MutableSet<String>).add("app.other") }
        silenced shouldBe setOf(KHECK_PREFIX, REQUESTS)
    }

    test("a closed builder refuses every change") {
        val builder = builderKeptBeyondItsBlock().shouldNotBeNull()
        shouldThrow<IllegalStateException> { builder.logger = Logger.None }
        shouldThrow<IllegalStateException> { builder.failures = FailureLogging.Full }
        shouldThrow<IllegalStateException> { builder.areSourcesLogged = true }
        shouldThrow<IllegalStateException> { builder.silence(REQUESTS) }
        shouldThrow<IllegalStateException> { builder.unsilence(REQUESTS) }
    }

    test("a logger that throws, even a cancellation, changes no metric and is counted") {
        failures.forEach { failure ->
            val failing = loggingTo(RecordingLogger(failure = failure))
            val registry = testRegistry { logging = failing }
            val requests = registry.counterOf(REQUESTS, "method")
            requests.with("GET").increment()
            registry.counter("1nvalid") { }
            registry.sums(REQUESTS) shouldContainExactly listOf(1.0)
            registry.loggingFailures shouldBeGreaterThan 0L
            registry.sums("kollect.logging.failures").single() shouldBeGreaterThan 0.0
        }
    }

    test("a logger whose children cannot be made is counted by the registry and the health") {
        val broken = loggingTo(BrokenLogger { IllegalStateException(BROKEN) })
        val registry = testRegistry { logging = broken }
        registry.loggingFailures shouldBeGreaterThan 0L
        val health = healthRegistry {
            logging = broken
            indicator("up") { Health.Up }
        }
        health.evaluate()
        health.loggingFailures shouldBeGreaterThan 0L
    }

    test("hostile names reach only the values of fields, never a message") {
        val logger = RecordingLogger()
        val registry = testRegistry { logging = loggingTo(logger) }
        HostileFragments.all.forEach { fragment -> registry.counter("app.$fragment") { } }
        logger.messages.toSet() shouldBe setOf(
            "A registry was created",
            "A family was declared",
            "A declaration of a family was refused",
        )
        val refusedNames = logger.of("A declaration of a family was refused").map { record -> record.text(METRIC_NAME) }
        refusedNames.shouldNotBeEmpty()
        refusedNames.forEach { name -> name.shouldNotBeNull() shouldStartWith "app." }
    }
})
