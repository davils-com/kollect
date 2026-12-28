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

import com.davils.kollect.core.limit.spanLimits
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runInterruptible
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val THREADS: Int = 8
private const val ROUNDS: Int = 2_000
private const val LIMIT: Int = 5
private const val WAIT_SECONDS: Long = 60L

private suspend fun race(work: (Int) -> Unit) {
    val pool = Executors.newFixedThreadPool(THREADS)
    val start = CountDownLatch(1)
    repeat(THREADS) { thread ->
        pool.execute {
            start.await()
            work(thread)
        }
    }
    start.countDown()
    pool.shutdown()
    runInterruptible { pool.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS) } shouldBe true
}

class SpanConcurrencyTest : FunSpec({
    test("many threads that add to one span and end it leave one record that adds up") {
        val spans = ConcurrentLinkedQueue<SpanRecord>()
        val recorder = spanRecorder(sink = { span -> spans.add(span) }) {
            limits = spanLimits { maximumAttributes = LIMIT }
        }
        repeat(ROUNDS / THREADS) {
            spans.clear()
            val span = recorder.start("work")
            race { thread -> span.attribute(key = "k$thread", value = "v") }
            race { span.end(SpanOutcome.Ok) }
            val record = spans.single()
            record.attributes shouldHaveSize LIMIT
            record.droppedAttributes shouldBe THREADS - LIMIT
        }
    }

    test("spans of many threads get ids of their own") {
        val spans = ConcurrentLinkedQueue<SpanRecord>()
        val recorder = spanRecorder(sink = { span -> spans.add(span) })
        race { repeat(ROUNDS) { recorder.start("work").end(SpanOutcome.Ok) } }
        spans.map { span -> span.context.spanId }.distinct() shouldHaveSize THREADS * ROUNDS
        recorder.failures shouldBe 0L
    }
})
