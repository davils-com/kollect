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

package com.davils.kollect.core.slo

import com.davils.kollect.core.MetricViolationCodes
import com.davils.kollect.core.fixture.checkValue
import com.davils.kore.core.validation.report.ValidationException
import com.davils.kore.core.validation.violation.ViolationCode
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.Arb
import io.kotest.property.arbitrary.numericDouble
import io.kotest.property.checkAll
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val THREE_NINES: Double = 0.999
private const val TWO_NINES: Double = 0.99
private const val BELOW_MINIMUM: Double = 0.899_99
private const val ABOVE_MAXIMUM: Double = 0.999_991
private const val PRECISION: Double = 1e-12
private const val ONE_TENTH: Double = 0.1
private const val ONE_HUNDREDTH: Double = 0.01
private const val ONE_THOUSANDTH: Double = 0.001
private const val ONE_HUNDRED_THOUSANDTH: Double = 0.000_01
private val targets: Arb<Double> =
    Arb.numericDouble(min = Objective.MINIMUM_TARGET, max = Objective.MAXIMUM_TARGET)
private val THRESHOLD: Duration = 300.milliseconds

private fun builderKeptBeyondItsBlock(): ObjectiveBuilder? {
    var captured: ObjectiveBuilder? = null
    objective {
        target = THREE_NINES
        captured = this
    }
    return captured
}

private fun codeOf(configure: ObjectiveBuilder.() -> Unit): ViolationCode {
    val failure = shouldThrow<ValidationException> { objective(configure) }
    val violations = failure.report.violations
    return violations.single().code
}

class ObjectiveTest : FunSpec({
    test("without a threshold is an availability objective that allows the rest of its target") {
        val built = objective { target = THREE_NINES }
        val availability = built.shouldBeInstanceOf<Objective.Availability>()
        availability.target shouldBe THREE_NINES
        availability.allowedErrorRatio shouldBe ONE_THOUSANDTH
        availability.toString() shouldBe "Availability(0.999)"
    }

    test("with a threshold is a latency objective at the percentile of its target") {
        val built = objective {
            target = TWO_NINES
            threshold = THRESHOLD
        }
        val latency = built.shouldBeInstanceOf<Objective.Latency>()
        latency.threshold shouldBe THRESHOLD
        latency.allowedErrorRatio shouldBe ONE_HUNDREDTH
        latency.toString() shouldBe "Latency(300ms at 0.99)"
    }

    test("accepts both ends of the range of targets and refuses what lies past them") {
        objective { target = Objective.MINIMUM_TARGET }.allowedErrorRatio shouldBe ONE_TENTH
        objective { target = Objective.MAXIMUM_TARGET }.allowedErrorRatio shouldBe ONE_HUNDRED_THOUSANDTH
        codeOf { target = BELOW_MINIMUM } shouldBe MetricViolationCodes.OUT_OF_RANGE
        codeOf { target = ABOVE_MAXIMUM } shouldBe MetricViolationCodes.OUT_OF_RANGE
        codeOf { target = 1.0 } shouldBe MetricViolationCodes.OUT_OF_RANGE
        codeOf { } shouldBe MetricViolationCodes.OUT_OF_RANGE
        codeOf {
            target = Double.NaN
            threshold = THRESHOLD
        } shouldBe MetricViolationCodes.OUT_OF_RANGE
    }

    test("refuses a threshold that is not positive and finite") {
        codeOf {
            target = TWO_NINES
            threshold = Duration.ZERO
        } shouldBe MetricViolationCodes.NOT_POSITIVE
        codeOf {
            target = TWO_NINES
            threshold = Duration.INFINITE
        } shouldBe MetricViolationCodes.NOT_POSITIVE
        val failure = shouldThrow<ValidationException> { objective { target = Double.POSITIVE_INFINITY } }
        failure.message shouldContain "0.9..0.99999"
    }

    test("cannot be changed once it was built") {
        val builder = builderKeptBeyondItsBlock().shouldBeInstanceOf<ObjectiveBuilder>()
        shouldThrow<IllegalStateException> { builder.target = TWO_NINES }
        shouldThrow<IllegalStateException> { builder.threshold = THRESHOLD }
    }

    test("compares, hashes and shows by value") {
        checkValue(
            objective { target = THREE_NINES } to objective { target = THREE_NINES },
            objective { target = TWO_NINES },
            objective {
                target = THREE_NINES
                threshold = THRESHOLD
            },
        )
        val latency = objective {
            target = TWO_NINES
            threshold = THRESHOLD
        }
        checkValue(
            latency to objective {
                target = TWO_NINES
                threshold = THRESHOLD
            },
            objective {
                target = THREE_NINES
                threshold = THRESHOLD
            },
            objective {
                target = TWO_NINES
                threshold = THRESHOLD * 2
            },
            objective { target = TWO_NINES },
        )
    }

    test("allows the complement of every target in the range, positive and at most one tenth") {
        checkAll(targets) { chosen ->
            val allowed = objective { target = chosen }.allowedErrorRatio
            val complement = 1.0 - chosen
            allowed shouldBe (complement plusOrMinus PRECISION)
            val isWithin = allowed > 0.0 && allowed <= 1.0 - Objective.MINIMUM_TARGET + PRECISION
            isWithin shouldBe true
        }
    }
})
