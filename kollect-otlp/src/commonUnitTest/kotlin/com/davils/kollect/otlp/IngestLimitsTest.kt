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

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration.Companion.seconds

private const val VALIDATED: String = "validate, compare and show"
private const val CHANGED: Int = 2

class IngestLimitsTest : FunSpec({
    test(VALIDATED) {
        val limits = ingestLimits { maximumSources = CHANGED }
        ingestLimits(limits) { maximumSeries = CHANGED }.maximumSources shouldBe CHANGED
        limits shouldNotBe IngestLimits.Default
        IngestLimits.Default.equals(1) shouldBe false
        ingestLimits { } shouldBe IngestLimits.Default
        ingestLimits { }.hashCode() shouldBe IngestLimits.Default.hashCode()
        limits.toString() shouldContain "sources=$CHANGED"
        shouldThrow<ValidationException> {
            ingestLimits { maximumPointAge = IngestLimits.HARD_POINT_AGE + 1.seconds }
        }
    }
})
