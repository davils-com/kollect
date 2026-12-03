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

import com.davils.kheck.api.LogLevel
import com.davils.kollect.core.filter.FilterDecision
import com.davils.kollect.core.filter.MeterFilter
import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.counterOf
import com.davils.kollect.core.fixture.counts
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.number
import com.davils.kollect.core.fixture.testRegistry
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.fixture.texts
import com.davils.kollect.core.limit.RegistryLimits
import com.davils.kollect.core.limit.registryLimits
import com.davils.kollect.core.name.MetricName
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

private const val REQUESTS: String = "app.requests"
private const val DECLARED: String = "A family was declared"
private const val REFUSED: String = "A declaration of a family was refused"
private const val REJECTED: String = "The registry rejected measurements"
private const val OVERFLOWED: String = "A family reached its limit of series and records new series in its overflow"
private const val UNREADABLE: String = "A family could not be read for a snapshot"
private const val FILTER_FAILED: String = "A filter of the registry failed"
private const val METRIC_NAME: String = "kollect.metric.name"
private const val REFUSAL: String = "kollect.refusal"
private const val FAILURE_TYPE: String = "error.type"
private const val BROKEN: String = "broken"
private const val BAD_NAME: String = "Bad name"
private const val DENIED: String = "app.denied"
private const val METHOD: String = "method"
private const val AFTER_CLOSE: String = "after.close"
private const val KHECK_RECORDS: String = "kheck.logging.records"

private val FAMILY_LIMIT: Long = RegistryLimits.Default.maximumFamilies.toLong()

private fun RecordingLogger.declaredNames(): List<String?> = of(DECLARED).map { record -> record.text(METRIC_NAME) }

class RegistryLoggingTest : FunSpec({
    context("the life of a registry") {
        test("is written to the child registry") {
            val logger = RecordingLogger()
            val registry = testRegistry { logging = loggingTo(logger) }
            val requests = registry.counterOf(REQUESTS, METHOD)
            requests.with("GET").increment()
            registry.snapshot()
            registry.remove(MetricName.of(REQUESTS))
            registry.close()

            logger.lines shouldContainAll listOf(
                "Debug kollect.registry: A registry was created",
                "Debug kollect.registry: $DECLARED",
                "Trace kollect.registry: The registry took a snapshot",
                "Debug kollect.registry: A family was removed",
                "Info kollect.registry: The registry closed",
            )
            val created = logger.single("A registry was created")
            created.number("kollect.limit.families") shouldBe FAMILY_LIMIT
            val declared = logger.of(DECLARED).single { record -> record.text(METRIC_NAME) == REQUESTS }
            declared.text("kollect.metric.kind") shouldBe "Counter"
            declared.text("kollect.metric.unit") shouldBe ""
            declared.texts("kollect.label.keys") shouldBe listOf(METHOD)
            val snapshot = logger.single("The registry took a snapshot")
            snapshot.number("kollect.unreadable") shouldBe 0L
            logger.declaredNames() shouldContain "kollect.logging.failures"
            registry.loggingFailures shouldBe 0L
        }

        test("writes nothing without a logger, at a level below the threshold or with the level off") {
            testRegistry().loggingFailures shouldBe 0L
            val quiet = RecordingLogger(threshold = LogLevel.Off)
            val registry = testRegistry { logging = loggingTo(quiet) }
            registry.counterOf(REQUESTS).meter.add(-1L)
            registry.snapshot()
            registry.close()
            quiet.records.shouldBeEmpty()
        }
    }

    context("refused declarations") {
        test("carry the refusal and what refused them") {
            val logger = RecordingLogger()
            val registry = testRegistry {
                limits = registryLimits { maximumFamilies = 7 }
                logging = loggingTo(logger)
                filter(MeterFilter.denyPrefix("denied."))
            }
            registry.counter(BAD_NAME)
            registry.counter("denied.requests")
            registry.counter(REQUESTS)
            registry.gauge(REQUESTS)
            registry.counter("one.more")
            registry.close()
            registry.counter(AFTER_CLOSE)

            val refusals = logger.of(REFUSED).associate { record -> record.text(METRIC_NAME) to record }
            refusals.getValue(BAD_NAME).text(REFUSAL) shouldBe "invalid"
            refusals.getValue(BAD_NAME).level shouldBe LogLevel.Warn
            (refusals.getValue(BAD_NAME).text("kollect.problem") != null) shouldBe true
            refusals.getValue("denied.requests").text(REFUSAL) shouldBe "denied"
            refusals.getValue(REQUESTS).text(REFUSAL) shouldBe "conflict"
            refusals.getValue(REQUESTS).text("kollect.reason") shouldBe "Counter"
            refusals.getValue("one.more").text("kollect.limit") shouldBe "maximumFamilies"
            refusals.getValue(AFTER_CLOSE).level shouldBe LogLevel.Info
            refusals.getValue(AFTER_CLOSE).text(REFUSAL) shouldBe "closed"
        }

        test("by a failing filter show the type of the failure, and the failure itself only on request") {
            val logger = RecordingLogger()
            val registry = testRegistry {
                logging = loggingTo(logger)
                filter { error(BROKEN) }
            }
            registry.counter(REQUESTS)
            val failed = logger.of(FILTER_FAILED).last()
            failed.level shouldBe LogLevel.Warn
            failed.text(FAILURE_TYPE) shouldBe "IllegalStateException"
            failed.cause.shouldBeNull()
            val full = RecordingLogger()
            testRegistry {
                logging = loggingTo(full) { failures = FailureLogging.Full }
                filter { error(BROKEN) }
            }.counter(REQUESTS)
            val failures = full.of(FILTER_FAILED)
            failures.last().cause.shouldBeInstanceOf<IllegalStateException>()
        }
    }

    context("the trouble of families") {
        test("an overflow is written once, when it begins") {
            val logger = RecordingLogger()
            val registry = testRegistry {
                limits = registryLimits { maximumSeriesPerFamily = 2 }
                logging = loggingTo(logger)
            }
            val family = registry.counterOf(REQUESTS, METHOD)
            listOf("a", "b", "c", "d").forEach { method -> family.with(method).increment() }
            registry.snapshot()
            registry.snapshot()
            val overflow = logger.single(OVERFLOWED)
            overflow.level shouldBe LogLevel.Warn
            overflow.text(METRIC_NAME) shouldBe REQUESTS
        }

        test("an unreadable family shows why, with the failure of its callback") {
            val logger = RecordingLogger()
            val registry = testRegistry { logging = loggingTo(logger) }
            registry.observedGauge("pool.size") { error(BROKEN) }
            registry.snapshot()
            val unreadable = logger.single(UNREADABLE)
            unreadable.text("kollect.reason") shouldBe "CallbackFailed"
            unreadable.text(FAILURE_TYPE) shouldBe "IllegalStateException"
            logger.single("The registry took a snapshot").number("kollect.unreadable") shouldBe 1L
        }

        test("rejected measurements are written once per snapshot, counted by reason") {
            val logger = RecordingLogger()
            val registry = testRegistry { logging = loggingTo(logger) }
            val counter = registry.counterOf(REQUESTS).meter
            counter.add(-1L)
            counter.add(-1L)
            val sizes = registry.counterOf("app.sizes", "size")
            sizes.with("a\u0000").increment()
            registry.snapshot()
            registry.snapshot()
            val rejected = logger.single(REJECTED)
            rejected.level shouldBe LogLevel.Warn
            rejected.counts("kollect.rejections") shouldBe mapOf("Negative" to 2L, "InvalidLabels" to 1L)
        }
    }

    context("silenced families") {
        test("keep their records out of the log, the families of kheck by default") {
            val logger = RecordingLogger()
            val registry = testRegistry {
                logging = loggingTo(logger) { silence("app") }
                filter { descriptor ->
                    FilterDecision.Deny.takeIf { descriptor.name.value == DENIED } ?: FilterDecision.Neutral
                }
            }
            registry.counter(REQUESTS)
            registry.counter(DENIED)
            registry.counter(KHECK_RECORDS)
            registry.counter("application.requests")
            val names = logger.declaredNames()
            names shouldNotContain REQUESTS
            names shouldNotContain KHECK_RECORDS
            names shouldContain "application.requests"
            logger.of(REFUSED).shouldBeEmpty()
        }

        test("are written again once they are unsilenced") {
            val logger = RecordingLogger()
            val registry = testRegistry { logging = loggingTo(logger) { unsilence("kheck.logging") } }
            registry.counter(KHECK_RECORDS)
            logger.declaredNames() shouldContain KHECK_RECORDS
        }
    }
})
