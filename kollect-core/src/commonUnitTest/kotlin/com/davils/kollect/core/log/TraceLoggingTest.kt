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

import com.davils.kollect.core.fixture.RecordingLogger
import com.davils.kollect.core.fixture.loggingTo
import com.davils.kollect.core.fixture.text
import com.davils.kollect.core.trace.AttributeRedaction
import com.davils.kollect.core.trace.Sampler
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.spanRecorder
import com.davils.kore.core.random.Entropy
import com.davils.kore.kheck.LogLevel
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.longs.shouldBeGreaterThan
import io.kotest.matchers.shouldBe

private const val BROKEN: String = "broken"
private const val HOOKS: Long = 3L
private const val SECRET: String = "visible-nowhere"

class TraceLoggingTest : FunSpec({
    test("a recorder that works writes nothing") {
        val logger = RecordingLogger()
        val recorder = spanRecorder(sink = { }) { logging = loggingTo(logger) }
        recorder.start("work").end(SpanOutcome.Ok)
        logger.records.shouldBeEmpty()
    }

    test("the first failure of each hook is a warning on the child trace, without texts of the span") {
        val logger = RecordingLogger()
        val recorder = spanRecorder(sink = { error(BROKEN) }) {
            redaction = AttributeRedaction { error(BROKEN) }
            entropy = Entropy { error(BROKEN) }
            logging = loggingTo(logger)
        }
        repeat(2) {
            val span = recorder.start(SECRET)
            span.attribute(key = "k", value = SECRET)
            span.end(SpanOutcome.Ok)
        }
        logger.lines shouldContainExactly listOf(
            "Warn kollect.trace: A span recorder does not use the secure entropy of the platform",
            "Warn kollect.trace: The entropy of a span recorder failed; its later failures are not logged",
            "Warn kollect.trace: The redaction of a span recorder failed; its later failures are not logged",
            "Warn kollect.trace: The sink of a span recorder failed; its later failures are not logged",
        )
        logger.records.last().text("error.type") shouldBe "IllegalStateException"
        logger.records.any { record -> SECRET in record.toString() } shouldBe false
        recorder.failures shouldBeGreaterThan HOOKS
    }

    test("a failing sampler is a warning with its type") {
        val logger = RecordingLogger()
        val sampler = Sampler { _, _, _ -> error(BROKEN) }
        val recorder = spanRecorder(sink = { }) {
            this.sampler = sampler
            logging = loggingTo(logger)
        }
        recorder.start("work")
        val record = logger.single("The sampler of a span recorder failed; its later failures are not logged")
        record.level shouldBe LogLevel.Warn
    }

    test("a logger that throws disturbs no span and is counted") {
        val recorder = spanRecorder(sink = { error(BROKEN) }) {
            logging = loggingTo(RecordingLogger(failure = { IllegalStateException(BROKEN) }))
        }
        recorder.start("work").end(SpanOutcome.Ok)
        recorder.loggingFailures shouldBe 1L
    }
})
