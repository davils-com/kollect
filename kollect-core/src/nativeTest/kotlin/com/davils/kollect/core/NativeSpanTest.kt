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

import com.davils.kollect.core.limit.spanLimits
import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.SpanRecord
import com.davils.kollect.core.trace.spanRecorder
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val WORKERS: Int = 8
private const val ROUNDS: Int = 200
private const val LIMIT: Int = 5

private suspend fun onWorkers(work: (Int) -> Unit) {
    withContext(Dispatchers.Default) {
        coroutineScope { repeat(WORKERS) { worker -> launch { work(worker) } } }
    }
}

class NativeSpanTest : FunSpec({
    test("many threads that add to one span and end it leave one record that adds up") {
        val spans = Channel<SpanRecord>(Channel.UNLIMITED)
        val recorder = spanRecorder(sink = { span -> spans.trySend(span) }) {
            limits = spanLimits { maximumAttributes = LIMIT }
        }
        repeat(ROUNDS) {
            val span = recorder.start("work")
            onWorkers { worker -> span.attribute(key = "k$worker", value = "v") }
            onWorkers { span.end(SpanOutcome.Ok) }
            val record = spans.receive()
            record.attributes shouldHaveSize LIMIT
            record.droppedAttributes shouldBe WORKERS - LIMIT
            spans.tryReceive().isSuccess shouldBe false
        }
    }
})
