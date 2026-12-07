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

package com.davils.kollect.core.internal.siem

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Instant

private const val WHOLE_SECOND_SECONDS: Long = 1_700_000_000L
private const val SUB_MILLISECOND_NANOS: Long = 999_999_999L
private const val HALF_SECOND_MILLIS: Long = 1_700_000_000_500L

class SiemTimestampsTest : FunSpec({
    test("writes three fraction digits for a whole second") {
        SiemTimestamps.iso(Instant.fromEpochSeconds(WHOLE_SECOND_SECONDS)) shouldBe "2023-11-14T22:13:20.000Z"
    }

    test("keeps the milliseconds") {
        SiemTimestamps.iso(Instant.fromEpochMilliseconds(HALF_SECOND_MILLIS)) shouldBe "2023-11-14T22:13:20.500Z"
    }

    test("truncates a sub-millisecond instant instead of rounding it") {
        val at = Instant.fromEpochSeconds(
            epochSeconds = WHOLE_SECOND_SECONDS,
            nanosecondAdjustment = SUB_MILLISECOND_NANOS,
        )
        SiemTimestamps.iso(at) shouldBe "2023-11-14T22:13:20.999Z"
    }
})
