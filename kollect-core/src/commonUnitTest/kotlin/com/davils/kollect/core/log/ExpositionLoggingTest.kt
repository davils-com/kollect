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

import com.davils.kollect.core.exposition.ExpositionFormat
import com.davils.kollect.core.exposition.ExpositionResult
import com.davils.kollect.core.exposition.exposition
import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.counts
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.number
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.fixture.texts
import com.davils.kollect.core.limit.expositionLimits
import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.meter.MeasureUnit
import com.davils.kollect.core.meter.MeterKind
import com.davils.kollect.core.name.Labels
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.snapshot.FamilySnapshot
import com.davils.kollect.core.snapshot.GaugePoint
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kollect.core.snapshot.Temporality
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.time.Instant

private const val SNAPSHOT_SECONDS: Long = 1_700_000_000L
private const val SMALL: Int = 10
private const val QUEUE_SIZE: String = "queue.size"
private const val COLLIDING: String = "queue_size"
private const val FORMAT: String = "kollect.exposition.format"
private const val FAMILIES_REFUSED: String = "An exposition left out families it could not write"
private const val PAIRS: Int = 20
private const val COUNT: String = "kollect.count"
private const val SHOWN_NAMES: Int = 8

private fun gauge(name: String): FamilySnapshot {
    val at = Instant.fromEpochSeconds(SNAPSHOT_SECONDS)
    val descriptor = Descriptor(
        name = MetricName.of(name),
        kind = MeterKind.Gauge,
        unit = MeasureUnit.NONE,
        description = "",
        labelKeys = Labels.EMPTY.keys,
    )
    val point = GaugePoint(labels = Labels.EMPTY, start = at, value = 1.0, observedAt = at)
    return FamilySnapshot(descriptor, Temporality.Cumulative, listOf(point))
}

private fun snapshotOf(vararg names: String): MetricsSnapshot = snapshotOf(names.asList())

private fun snapshotOf(names: List<String>): MetricsSnapshot =
    MetricsSnapshot(Instant.fromEpochSeconds(SNAPSHOT_SECONDS), names.map(::gauge))

class ExpositionLoggingTest : FunSpec({
    test("a written exposition is written to the child exposition with one warning for the families it left out") {
        val logger = RecordingLogger()
        val exposition = exposition { logging = loggingTo(logger) }
        val result = exposition.write(ExpositionFormat.PrometheusText, snapshotOf(QUEUE_SIZE, COLLIDING))
        val bytes = result.shouldBeInstanceOf<ExpositionResult.Written>().payload.size
        logger.lines shouldContainExactly listOf(
            "Debug kollect.exposition: An exposition was written",
            "Warn kollect.exposition: $FAMILIES_REFUSED",
        )
        val written = logger.single("An exposition was written")
        written.text(FORMAT) shouldBe "PrometheusText"
        written.number("kollect.families") shouldBe 1L
        written.number("kollect.series") shouldBe 1L
        written.number("kollect.bytes") shouldBe bytes.toLong()
        written.number(COUNT) shouldBe 1L
        val refused = logger.single(FAMILIES_REFUSED)
        refused.number(COUNT) shouldBe 1L
        refused.counts("kollect.exposition.problems") shouldBe mapOf("NameCollision" to 1L)
        refused.texts("kollect.exposition.refused_families") shouldContainExactly listOf(COLLIDING)
        exposition.loggingFailures shouldBe 0L
    }

    test("a refused family of a silenced prefix is not written") {
        val logger = RecordingLogger()
        val exposition = exposition { logging = loggingTo(logger) { silence(COLLIDING) } }
        exposition.write(ExpositionFormat.OpenMetrics, snapshotOf(QUEUE_SIZE, COLLIDING))
        logger.of(FAMILIES_REFUSED).size shouldBe 0
    }

    test("many refused families are one warning that names only the first of them") {
        val logger = RecordingLogger()
        val exposition = exposition { logging = loggingTo(logger) }
        val names = (0 until PAIRS).flatMap { index -> listOf("q$index.size", "q${index}_size") }
        exposition.write(ExpositionFormat.PrometheusText, snapshotOf(names))
        val refused = logger.single(FAMILIES_REFUSED)
        refused.number(COUNT) shouldBe PAIRS.toLong()
        refused.texts("kollect.exposition.refused_families").size shouldBe SHOWN_NAMES
    }

    test("an exposition refused by a limit is a warning that names the limit") {
        val logger = RecordingLogger()
        val exposition = exposition {
            limits = expositionLimits { maximumBytes = SMALL }
            logging = loggingTo(logger)
        }
        exposition.write(ExpositionFormat.OpenMetrics, snapshotOf(QUEUE_SIZE))
        val refused = logger.single("An exposition was refused because it exceeds a limit")
        refused.level shouldBe LogLevel.Warn
        refused.text(FORMAT) shouldBe "OpenMetrics"
        refused.text("kollect.limit") shouldBe "maximumBytes"
    }
})
