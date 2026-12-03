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
package com.davils.kollect.core

import com.davils.kollect.core.fixture.CancellingSpan
import com.davils.kollect.core.fixture.testRegistry
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.snapshot.Unreadability
import com.davils.kollect.core.trace.Span
import com.davils.kollect.core.trace.SpanKind
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.Tracer
import com.davils.kollect.core.trace.metered
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlin.coroutines.cancellation.CancellationException

private const val POOL: String = "pool.size"
private const val FOREIGN: String = "a foreign cancellation"

private fun foreign(): Nothing = throw CancellationException(FOREIGN)

class ForeignCancellationTest : FunSpec({
    context("a callback that does not suspend and throws a cancellation") {
        test("makes an observed family unreadable and leaves the caller running") {
            val registry = testRegistry()
            registry.observedGauge(POOL) { foreign() }
            val unreadable = registry.snapshot().unreadable.single()
            unreadable.name shouldBe MetricName.of(POOL)
            unreadable.reason shouldBe Unreadability.CallbackFailed
            currentCoroutineContext().isActive shouldBe true
        }

        test("refuses the family of a filter") {
            val registry = testRegistry { filter { foreign() } }
            val refused = registry.counter(POOL).shouldBeInstanceOf<Registration.Refused<*>>()
            refused.refusal shouldBe Refusal.FilterFailed
            currentCoroutineContext().isActive shouldBe true
        }

        test("starts a span that does nothing when the tracer fails") {
            val registry = testRegistry()
            val cancelling = object : Tracer {
                override fun start(operation: String, kind: SpanKind): Span = foreign()
            }
            val span = cancelling.metered(registry).start("work")
            span.attribute(key = "a", value = "b")
            span.end(SpanOutcome.Ok)
            currentCoroutineContext().isActive shouldBe true
        }

        test("still measures a span whose delegate fails") {
            val registry = testRegistry()
            val cancelling = object : Tracer {
                override fun start(operation: String, kind: SpanKind): Span = CancellingSpan
            }
            val span = cancelling.metered(registry).start("work")
            span.attribute(key = "a", value = "b")
            span.end(SpanOutcome.Error)
            currentCoroutineContext().isActive shouldBe true
        }
    }
})
