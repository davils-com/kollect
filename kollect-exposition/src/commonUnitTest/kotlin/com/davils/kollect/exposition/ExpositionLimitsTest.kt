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

package com.davils.kollect.exposition

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

private const val VALIDATED: String = "validate, compare and show"
private const val CHANGED: Int = 2

class ExpositionLimitsTest : FunSpec({
    test(VALIDATED) {
        val limits = expositionLimits { maximumBytes = CHANGED }
        limits.maximumBytes shouldBe CHANGED
        expositionLimits(limits) { maximumSeries = CHANGED }.maximumBytes shouldBe CHANGED
        limits shouldNotBe ExpositionLimits.Default
        ExpositionLimits.Default.equals(1) shouldBe false
        expositionLimits { } shouldBe ExpositionLimits.Default
        expositionLimits { }.hashCode() shouldBe ExpositionLimits.Default.hashCode()
        limits.toString() shouldContain "bytes=$CHANGED"
        shouldThrow<ValidationException> { expositionLimits { maximumBytes = ExpositionLimits.HARD_BYTES + 1 } }
    }
})
