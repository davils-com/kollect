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

package com.davils.kollect.core.limit

import com.davils.kore.core.validation.report.ValidationException
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val VALIDATED: String = "validate, compare and show"
private const val CHANGED: Int = 2

private val spanCeilings: List<Pair<Int, SpanLimitsBuilder.(Int) -> Unit>> = listOf(
    SpanLimits.HARD_ATTRIBUTES to { value -> maximumAttributes = value },
    SpanLimits.HARD_EVENTS to { value -> maximumEvents = value },
    SpanLimits.HARD_ATTRIBUTES_PER_EVENT to { value -> maximumAttributesPerEvent = value },
    SpanLimits.HARD_NAME_LENGTH to { value -> maximumNameLength = value },
    SpanLimits.HARD_VALUE_LENGTH to { value -> maximumValueLength = value },
)

class LimitsTest : FunSpec({
    context("registry limits") {
        test("start from the documented defaults") {
            val limits = RegistryLimits.Default
            limits.maximumFamilies shouldBe RegistryLimits.DEFAULT_FAMILIES
            limits.maximumSeriesPerFamily shouldBe RegistryLimits.DEFAULT_SERIES_PER_FAMILY
            limits.maximumSnapshotStall shouldBe 100.milliseconds
        }

        test("accept every hard ceiling and refuse one more") {
            registryLimits { maximumSeries = RegistryLimits.HARD_SERIES }.maximumSeries shouldBe
                RegistryLimits.HARD_SERIES
            shouldThrow<ValidationException> { registryLimits { maximumSeries = RegistryLimits.HARD_SERIES + 1 } }
            shouldThrow<ValidationException> { registryLimits { maximumLabels = 0 } }
            shouldThrow<ValidationException> { registryLimits { maximumSnapshotStall = Duration.ZERO } }
            shouldThrow<ValidationException> {
                registryLimits {
                    maximumSnapshotStall =
                        RegistryLimits.HARD_SNAPSHOT_STALL + 1.seconds
                }
            }
        }

        test("compare, hash and show by value") {
            val changed = registryLimits { maximumFamilies = CHANGED }
            registryLimits { } shouldBe RegistryLimits.Default
            registryLimits { }.hashCode() shouldBe RegistryLimits.Default.hashCode()
            changed shouldNotBe RegistryLimits.Default
            RegistryLimits.Default.equals("limits") shouldBe false
            changed.toString() shouldContain "families=$CHANGED"
        }

        test("start from their base") {
            val base = registryLimits { maximumLabels = CHANGED }
            registryLimits(base) { maximumFamilies = CHANGED }.maximumLabels shouldBe CHANGED
        }
    }

    context("span limits") {
        test(VALIDATED) {
            val limits = spanLimits { maximumEvents = CHANGED }
            spanLimits(limits) { maximumAttributes = CHANGED }.maximumEvents shouldBe CHANGED
            limits shouldNotBe SpanLimits.Default
            SpanLimits.Default.equals(1) shouldBe false
            spanLimits { } shouldBe SpanLimits.Default
            spanLimits { }.hashCode() shouldBe SpanLimits.Default.hashCode()
            limits.toString() shouldContain "events=$CHANGED"
        }

        test("accept every hard ceiling and refuse one more and none") {
            spanCeilings.forEach { [ceiling, set] ->
                spanLimits { set(ceiling) } shouldNotBe SpanLimits.Default
                shouldThrow<ValidationException> { spanLimits { set(ceiling + 1) } }
                shouldThrow<ValidationException> { spanLimits { set(0) } }
            }
        }
    }

    context("health limits") {
        test(VALIDATED) {
            val limits = healthLimits { maximumDepth = CHANGED }
            healthLimits(limits) { maximumMembers = CHANGED }.maximumDepth shouldBe CHANGED
            limits shouldNotBe HealthLimits.Default
            HealthLimits.Default.equals(1) shouldBe false
            healthLimits { } shouldBe HealthLimits.Default
            healthLimits { }.hashCode() shouldBe HealthLimits.Default.hashCode()
            limits.toString() shouldContain "depth=$CHANGED"
            shouldThrow<ValidationException> {
                healthLimits {
                    maximumCheckTimeout =
                        HealthLimits.HARD_CHECK_TIMEOUT + 1.seconds
                }
            }
        }
    }
})
