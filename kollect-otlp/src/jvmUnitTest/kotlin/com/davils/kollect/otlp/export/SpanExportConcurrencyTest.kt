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

package com.davils.kollect.otlp.export

import com.davils.kollect.core.trace.SpanOutcome
import com.davils.kollect.core.trace.spanRecorder
import com.davils.kollect.otlp.resource
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.comparables.shouldBeLessThan
import io.kotest.matchers.longs.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runInterruptible
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

private const val THREADS: Int = 8
private const val SPANS: Int = 20_000
private const val QUEUED: Int = 256
private const val WAIT_SECONDS: Long = 60L

private fun ExportAccounting.settled(): Long = delivered + rejected + dropped.values.sum()

private fun workers(dispatcher: CoroutineDispatcher = Dispatchers.Default): CoroutineScope = CoroutineScope(dispatcher)

private suspend fun flood(exporter: SpanExporter): Boolean {
    val recorder = spanRecorder(exporter)
    val pool = Executors.newFixedThreadPool(THREADS)
    repeat(THREADS) {
        pool.execute { repeat(SPANS) { recorder.start("work").end(SpanOutcome.Ok) } }
    }
    pool.shutdown()
    while (!pool.isTerminated) {
        val accounting = exporter.accounting()
        accounting.pending shouldBe accounting.produced - accounting.settled()
        accounting.pending shouldBeGreaterThanOrEqual 0L
    }
    return runInterruptible { pool.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS) }
}

class SpanExportConcurrencyTest : FunSpec({
    test("every span of many threads is accounted for while the exporter sends") {
        val scope = workers()
        val exporter = spanExporter(scope, resource("shop"), { Delivery.Accepted() }) {
            limits = spanExportLimits { maximumQueuedSpans = QUEUED }
        }
        flood(exporter) shouldBe true
        val accounting = exporter.shutdown(WAIT_SECONDS.seconds)
        accounting.produced shouldBe (THREADS * SPANS).toLong()
        accounting.settled() shouldBe accounting.produced
        accounting.pending shouldBe 0L
        scope.cancel()
    }

    test("a receiver that never answers does not hold up a single thread") {
        val scope = workers()
        val exporter = spanExporter(scope, resource("shop"), { awaitCancellation() }) {
            limits = spanExportLimits { maximumQueuedSpans = QUEUED }
        }
        flood(exporter) shouldBe true
        exporter.accounting().pending shouldBe QUEUED.toLong()
        val accounting = exporter.shutdown(1.seconds)
        accounting.dropped[DropReason.ShutdownDeadline] shouldBe QUEUED.toLong()
        accounting.delivered shouldBeLessThan 1L
        scope.cancel()
    }
})
