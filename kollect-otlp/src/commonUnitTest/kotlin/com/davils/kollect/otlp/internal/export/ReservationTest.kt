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

package com.davils.kollect.otlp.internal.export

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val LIMIT: Long = 10L

class ReservationTest : FunSpec({
    test("reserves up to its limit, refuses one more and takes back what is released") {
        val reservation = Reservation(LIMIT)
        reservation.tryReserve(LIMIT - 1L) shouldBe true
        reservation.tryReserve(2L) shouldBe false
        reservation.tryReserve(1L) shouldBe true
        reservation.tryReserve(1L) shouldBe false
        reservation.release(LIMIT)
        reservation.tryReserve(LIMIT + 1L) shouldBe false
        reservation.tryReserve(Long.MAX_VALUE) shouldBe false
        reservation.tryReserve(LIMIT) shouldBe true
    }
})
