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

package com.davils.kollect.core.trace

import com.davils.kollect.core.fixture.SPAN
import com.davils.kollect.core.fixture.TRACE
import com.davils.kollect.core.fixture.checkValue
import com.davils.kollect.core.fixture.remoteParent
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.string
import io.kotest.property.checkAll

private const val SAMPLED: String = "00-$TRACE-$SPAN-01"
private const val UNSAMPLED: String = "00-$TRACE-$SPAN-00"
private const val MAXIMUM_FUZZ_LENGTH: Int = 80
private const val HUGE: Int = 1_000_000

private val NO_TRACE: String = "0".repeat(TraceId.LENGTH)
private val NO_SPAN: String = "0".repeat(SpanId.LENGTH)
private val OTHER_SPAN: SpanId = SpanId.of(TRACE.take(SpanId.LENGTH))

class SpanContextTest : FunSpec({
    context("a traceparent") {
        test("is read as a remote parent and written back unchanged") {
            val sampled = SpanContext.parse(SAMPLED).shouldNotBeNull()
            sampled shouldBe remoteParent()
            sampled.traceparent shouldBe SAMPLED
            val unsampled = SpanContext.parse(UNSAMPLED).shouldNotBeNull()
            unsampled shouldBe remoteParent(isSampled = false)
            unsampled.traceparent shouldBe UNSAMPLED
        }

        test("gives only its sampled flag") {
            SpanContext.parse("00-$TRACE-$SPAN-ff").shouldNotBeNull().traceparent shouldBe SAMPLED
            SpanContext.parse("00-$TRACE-$SPAN-02").shouldNotBeNull().traceparent shouldBe UNSAMPLED
        }

        test("of a later version may carry more fields") {
            SpanContext.parse("01-$TRACE-$SPAN-01") shouldBe remoteParent()
            SpanContext.parse("cc-$TRACE-$SPAN-01-what-the-future-holds") shouldBe remoteParent()
            SpanContext.parse("cc-$TRACE-$SPAN-01-" + "x".repeat(HUGE)) shouldBe remoteParent()
        }

        listOf(
            "" to "is empty",
            "00-$TRACE-$SPAN-0" to "is too short",
            "$SAMPLED-extra" to "of version 00 carries more fields",
            "cc-$TRACE-$SPAN-01x" to "carries more digits than its flags have",
            "ff-$TRACE-$SPAN-01" to "has the invalid version",
            "0g-$TRACE-$SPAN-01" to "has a version that is no number",
            "00-$NO_TRACE-$SPAN-01" to "has a trace id of zeros",
            "00-$TRACE-$NO_SPAN-01" to "has a span id of zeros",
            "00-${TRACE.uppercase()}-$SPAN-01" to "has upper-case digits",
            "00-$TRACE-$SPAN-0g" to "has flags that are no number",
            "00_$TRACE-$SPAN-01" to "lacks its first separator",
            "00-${TRACE}_$SPAN-01" to "lacks its second separator",
            "00-$TRACE-${SPAN}_01" to "lacks its third separator",
            " $UNSAMPLED" to "starts with a space",
            "00-$TRACE-$SPAN-0\n" to "holds a control character",
        ).forEach { [text, defect] ->
            test("that $defect is refused") {
                SpanContext.parse(text).shouldBeNull()
            }
        }

        test("of any text is read or refused, never anything else") {
            checkAll(Arb.string(0..MAXIMUM_FUZZ_LENGTH), Arb.int(SAMPLED.indices)) { text, index ->
                val changed = SAMPLED.take(index) + text + SAMPLED.drop(index + 1)
                val contexts = listOf(text, changed).mapNotNull(SpanContext::parse)
                contexts.forEach { context ->
                    SpanContext.parse(context.traceparent) shouldBe context
                }
            }
        }
    }

    test("ids are lower-case hexadecimal digits that are not all zero") {
        TraceId.of(TRACE).toString() shouldBe TRACE
        SpanId.of(SPAN).toString() shouldBe SPAN
        TraceId.ofOrNull(TRACE) shouldBe TraceId.of(TRACE)
        SpanId.ofOrNull(SPAN) shouldBe SpanId.of(SPAN)
        listOf(NO_TRACE, SPAN, TRACE.uppercase(), "").forEach { text -> TraceId.ofOrNull(text).shouldBeNull() }
        listOf(NO_SPAN, TRACE, SPAN.uppercase(), "").forEach { text -> SpanId.ofOrNull(text).shouldBeNull() }
    }

    test("the refusal of an id shows hostile text escaped") {
        val hostile = "\n\u001B[31m"
        val trace = shouldThrow<IllegalArgumentException> { TraceId.of(hostile) }
        trace.message.orEmpty() shouldNotContain "\n"
        val span = shouldThrow<IllegalArgumentException> { SpanId.of(hostile) }
        span.message.orEmpty() shouldNotContain "\u001B"
    }

    test("contexts compare by every part") {
        val [trace, span] = remoteParent().let { parent -> parent.traceId to parent.spanId }
        checkValue(
            remoteParent() to remoteParent(),
            remoteParent(isSampled = false),
            SpanContext(traceId = trace, spanId = span, isSampled = true),
            SpanContext(traceId = TraceId.of(SPAN + SPAN), spanId = span, isSampled = true, isRemote = true),
            SpanContext(traceId = trace, spanId = OTHER_SPAN, isSampled = true, isRemote = true),
        )
        remoteParent().toString() shouldBe "SpanContext($SAMPLED, isRemote=true)"
    }
})
