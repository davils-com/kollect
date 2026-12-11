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
import com.davils.kollect.otlp.export.OtlpResponses
import com.davils.kollect.otlp.export.exportLimits
import com.davils.kollect.otlp.fixture.counterOf
import com.davils.kollect.otlp.fixture.histogramOf
import com.davils.kollect.otlp.fixture.testRegistry
import com.davils.kollect.otlp.fixture.withoutOwnFamilies
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe

private const val CONTINUE: Int = 100
private const val MANY: Int = 20
private const val FAMILIES: Int = 3
private const val SPLIT_BYTES: Int = 2_048

class BranchTest : FunSpec({
    test("small rules of answers") {
        OtlpResponses.deliveryOf(CONTINUE) shouldBe Delivery.Rejected
        resource("shop")["missing"].shouldBeNull()
    }

    test("an encoder splits by bytes and writes histograms without values") {
        val registry = testRegistry()
        registry.histogramOf("app.latency")
        repeat(FAMILIES) { familyIndex ->
            val family = registry.counterOf("app.requests.r$familyIndex", "method")
            repeat(MANY) { index -> family.with("method-number-$index").increment() }
        }
        val batch = encodeOtlp(
            registry.snapshot().withoutOwnFamilies(),
            resource("shop"),
            exportLimits { maximumPayloadBytes = SPLIT_BYTES },
        )
        batch.payloads.size shouldBeGreaterThan 1
    }
})
