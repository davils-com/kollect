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

import com.davils.kollect.core.fixture.NumberSpec
import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.counts
import com.davils.kollect.core.fixture.gauge
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.metric
import com.davils.kollect.core.fixture.number
import com.davils.kollect.core.fixture.otlpRequest
import com.davils.kollect.core.fixture.testClock
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.limit.IngestLimits
import com.davils.kollect.core.limit.ingestLimits
import com.davils.kollect.core.meter.MeasureUnit
import com.davils.kollect.core.meter.MeterKind
import com.davils.kollect.core.otlp.OtlpIngestion
import com.davils.kollect.core.otlp.OtlpIngestionBuilder
import com.davils.kollect.core.otlp.Source
import com.davils.kollect.core.otlp.otlpIngestion
import com.davils.kore.kheck.LogLevel
import com.davils.kore.testing.TestClock
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.minutes

private const val PROTOBUF: String = "application/x-protobuf"
private const val TEMPERATURE: String = "client.temperature"
private const val REFUSED: String = "An ingestion refused a request"
private const val VERDICT: String = "kollect.ingest.verdict"
private const val SOURCE: String = "kollect.ingest.source"
private const val SMALL_BODY: Int = 4
private const val TENANT: String = "tenant-1"
private const val OK_STATUS: Long = 200L
private const val LENGTH_DELIMITED_FIELD_ONE: Byte = 0x0A
private const val LONG_LENGTH: Byte = 0x7F

private val TRUNCATED: ByteArray = byteArrayOf(LENGTH_DELIMITED_FIELD_ONE, LONG_LENGTH)

private val tenant: Source = Source.of(TENANT)

private fun temperature(name: String = TEMPERATURE): ByteArray =
    otlpRequest { metric(name) { gauge { number(NumberSpec(1.0)) } } }

private fun ingestionOf(
    logger: RecordingLogger,
    clock: TestClock = testClock(),
    configure: OtlpIngestionBuilder.() -> Unit = {},
): OtlpIngestion = otlpIngestion(clock) {
    acceptFamily(TEMPERATURE, MeterKind.Gauge, MeasureUnit.NONE)
    logging = loggingTo(logger)
    configure()
}

class IngestLoggingTest : FunSpec({
    test("an ingestion writes its creation and every accepted request to the child ingest") {
        val logger = RecordingLogger()
        val ingestion = ingestionOf(logger)
        ingestion.ingest(tenant, PROTOBUF, temperature())
        logger.lines shouldContainExactly listOf(
            "Debug kollect.ingest: An ingestion was created",
            "Debug kollect.ingest: An ingestion accepted a request",
        )
        logger.single("An ingestion was created").number("kollect.ingest.rules") shouldBe 1L
        val accepted = logger.single("An ingestion accepted a request")
        accepted.text(VERDICT) shouldBe "Accepted"
        accepted.number("http.response.status_code") shouldBe OK_STATUS
        accepted.number("kollect.ingest.accepted") shouldBe 1L
        accepted.number("kollect.bytes") shouldBe temperature().size.toLong()
        accepted.text(SOURCE).shouldBeNull()
        ingestion.loggingFailures shouldBe 0L
    }

    test("a request with rejected points is a warning with the counts per reason") {
        val logger = RecordingLogger()
        ingestionOf(logger).ingest(tenant, PROTOBUF, temperature("unknown"))
        val partial = logger.single("An ingestion accepted a request and rejected some of its points")
        partial.level shouldBe LogLevel.Warn
        partial.counts("kollect.rejections") shouldBe mapOf("UndeclaredFamily" to 1L)
    }

    test("a refused request is a warning with its verdict and, when malformed, its constant reason") {
        val logger = RecordingLogger()
        val ingestion = ingestionOf(logger) {
            limits = ingestLimits {
                maximumPayloadBytes = SMALL_BODY + 1
                maximumSources = 1
            }
        }
        ingestion.ingest(tenant, "application/json", ByteArray(1))
        ingestion.ingest(tenant, PROTOBUF, ByteArray(SMALL_BODY + 2))
        ingestion.ingest(tenant, PROTOBUF, TRUNCATED)
        logger.of(REFUSED).map { record -> record.text(VERDICT) } shouldContainExactly listOf(
            "UnsupportedContent",
            "TooLarge",
            "Malformed",
        )
        logger.of(REFUSED).forEach { record -> record.level shouldBe LogLevel.Warn }
        val malformed = logger.of(REFUSED).last()
        malformed.text("kollect.reason").shouldNotBeNull()
    }

    test("sources are logged only when the application opts in") {
        val logger = RecordingLogger()
        val ingestion = ingestionOf(logger) { logging = loggingTo(logger) { areSourcesLogged = true } }
        ingestion.ingest(tenant, PROTOBUF, temperature())
        ingestion.forget(tenant)
        ingestion.forget(tenant)
        logger.single("An ingestion accepted a request").text(SOURCE) shouldBe TENANT
        val forgot = logger.single("An ingestion forgot a source")
        forgot.level shouldBe LogLevel.Info
        forgot.text(SOURCE) shouldBe TENANT
    }

    test("sources that no longer hold series are written once") {
        val logger = RecordingLogger()
        val clock = testClock()
        val ingestion = ingestionOf(logger, clock)
        ingestion.ingest(tenant, PROTOBUF, temperature())
        clock.advanceBy(IngestLimits.Default.instanceExpiry + IngestLimits.Default.seriesExpiry + 1.minutes)
        ingestion.snapshot()
        ingestion.snapshot()
        val expired = logger.single("An ingestion dropped sources that no longer hold series")
        expired.level shouldBe LogLevel.Info
        expired.number("kollect.ingest.sources") shouldBe 1L
    }

    test("an ingestion without a logger writes nothing") {
        val logger = RecordingLogger(threshold = LogLevel.Off)
        ingestionOf(logger).ingest(tenant, PROTOBUF, temperature())
        logger.records.size shouldBe 0
        otlpIngestion(testClock()) { acceptAnyFamily("app.") }
            .ingest(tenant, PROTOBUF, temperature())
            .accepted shouldBe 0L
    }
})
