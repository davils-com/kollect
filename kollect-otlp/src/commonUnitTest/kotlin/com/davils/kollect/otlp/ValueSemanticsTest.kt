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

package com.davils.kollect.otlp

import com.davils.kollect.otlp.export.Delivery
import com.davils.kollect.otlp.export.DropReason
import com.davils.kollect.otlp.export.ExportAccounting
import com.davils.kollect.otlp.export.ExportEvent
import com.davils.kollect.otlp.fixture.checkValue
import com.davils.kollect.otlp.internal.SeriesId
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

private const val SEVEN: Int = 7
private const val HOURS_PER_DAY: Int = 24

class ValueSemanticsTest : FunSpec({
    test("export accounting compares by every part") {
        val dropped = mapOf(DropReason.Rejected to 1L)
        checkValue(
            ExportAccounting(produced = 1L, delivered = 1L, rejected = 1L, dropped = dropped, pending = 1L) to
                ExportAccounting(produced = 1L, delivered = 1L, rejected = 1L, dropped = dropped, pending = 1L),
            ExportAccounting(produced = 2L, delivered = 1L, rejected = 1L, dropped = dropped, pending = 1L),
            ExportAccounting(produced = 1L, delivered = 2L, rejected = 1L, dropped = dropped, pending = 1L),
            ExportAccounting(produced = 1L, delivered = 1L, rejected = 2L, dropped = dropped, pending = 1L),
            ExportAccounting(produced = 1L, delivered = 1L, rejected = 1L, dropped = emptyMap(), pending = 1L),
            ExportAccounting(produced = 1L, delivered = 1L, rejected = 1L, dropped = dropped, pending = 2L),
        )
    }

    test("series ids compare by every part") {
        checkValue(
            SeriesId(family = "f", instance = "i", values = listOf("a")) to
                SeriesId(family = "f", instance = "i", values = listOf("a")),
            SeriesId(family = "g", instance = "i", values = listOf("a")),
            SeriesId(family = "f", instance = "j", values = listOf("a")),
            SeriesId(family = "f", instance = "i", values = listOf("b")),
        )
    }

    test("results, events and ceilings show themselves") {
        Delivery.Throttled(1.seconds).toString() shouldBe "Throttled(retryAfter=1s)"
        val delivered = ExportEvent.Delivered(points = 1L, rejectedPoints = 0L)
        delivered.toString() shouldBe "Delivered(points=1, rejectedPoints=0)"
        IngestLimits.HARD_INSTANCE_EXPIRY shouldBe 1.days
        IngestLimits.HARD_SERIES_EXPIRY shouldBe SEVEN.days
        IngestLimits.HARD_CLOCK_SKEW shouldBe 1.days / HOURS_PER_DAY
    }
})
