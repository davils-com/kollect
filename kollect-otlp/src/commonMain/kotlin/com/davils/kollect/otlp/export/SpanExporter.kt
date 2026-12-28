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

@file:OptIn(DavilsInternal::class, ExperimentalAtomicApi::class)

package com.davils.kollect.otlp.export

import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.core.trace.SpanRecord
import com.davils.kollect.core.trace.SpanSink
import com.davils.kollect.otlp.Resource
import com.davils.kollect.otlp.internal.SpanWriter
import com.davils.kollect.otlp.internal.export.Backoff
import com.davils.kollect.otlp.internal.export.ExportLedger
import com.davils.kollect.otlp.internal.export.ExportSignal
import com.davils.kollect.otlp.internal.export.QueuedRequest
import com.davils.kollect.otlp.internal.export.RequestSender
import com.davils.kollect.otlp.internal.export.RetryPolicy
import com.davils.kollect.otlp.internal.export.SecureEntropy
import com.davils.kollect.otlp.internal.export.SpanQueue
import com.davils.kollect.otlp.internal.export.WaitingSpan
import com.davils.kollect.otlp.internal.log.ExportLog
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Sends ended spans to an OTLP receiver in batches, through a [Transport] the application chose.
 *
 * The exporter never delays the traced work: [accept] neither waits nor suspends, and once
 * [SpanExportLimits.maximumQueuedSpans] spans or [SpanExportLimits.maximumQueuedBytes] bytes are held, a further span
 * is dropped with [DropReason.QueueFull] until the receiver took some. A slow or dead receiver therefore costs spans
 * and never memory. Every span is accounted for in [accounting].
 *
 * The exporter runs one coroutine on the scope it was created with, chooses no dispatcher and starts no thread. It
 * sends one request at a time, when [SpanExportLimits.maximumSpansPerPayload] spans wait and at the latest after
 * [SpanExporterBuilder.interval]. A request that fails in a way that may pass is retried as [MetricExporter] does.
 *
 * The [Transport] sends the payload to the traces endpoint of the receiver, such as `/v1/traces`. Its own calls must
 * not be traced with the recorder that feeds this exporter, or every export would cause another.
 *
 * @since 3.1.0
 */
public class SpanExporter internal constructor(
    scope: CoroutineScope,
    resource: Resource,
    transport: Transport,
    builder: SpanExporterBuilder,
) : SpanSink {
    private val limits: SpanExportLimits = builder.limits
    private val writer: SpanWriter = SpanWriter(resource, limits)
    private val log: ExportLog = ExportLog(LogWriter(builder.logging), ExportSignal.Traces)
    private val ledger: ExportLedger = ExportLedger()
    private val sender: RequestSender = RequestSender(
        transport = transport,
        retries = RetryPolicy(
            maximumAttempts = limits.maximumAttempts,
            maximumRetryAfter = limits.maximumRetryAfter,
            backoff = Backoff(limits.maximumBackoff, builder.entropy) { cause ->
                log.entropyFailed(builder.entropy, cause)
            },
        ),
        ledger = ledger,
        log = log,
        observer = builder.observer,
    )
    private val interval: Duration = maxOf(a = builder.interval, b = 1.seconds)
    private val batchSize: Int = minOf(a = limits.maximumSpansPerPayload, b = limits.maximumQueuedSpans)
    private val queue: SpanQueue = SpanQueue(limits)
    private val refused: AtomicLong = AtomicLong(0L)
    private val wake: Channel<Unit> = Channel(Channel.CONFLATED)
    private val mutex: Mutex = Mutex()
    private val requests: ArrayDeque<QueuedRequest> = ArrayDeque()
    private var batch: List<WaitingSpan> = emptyList()
    private val worker: Job = scope.launch { exportContinuously(this) }

    /**
     * The calls of the logger of [SpanExporterBuilder.logging] that threw; such a call never disturbs the export.
     *
     * @since 3.1.0
     */
    public val loggingFailures: Long get() = log.writer.failureCount

    init {
        log.started(interval, null)
        if (builder.entropy !== SecureEntropy) log.insecureEntropy(builder.entropy)
    }

    /**
     * Takes [span] for the next batch, or drops and counts it if the queue is full or the exporter was shut down.
     *
     * It returns at once, whatever the receiver does, and is safe for concurrent use.
     *
     * @param span the ended span.
     * @since 3.1.0
     */
    override fun accept(span: SpanRecord) {
        ledger.produced(1L)
        val refusal = queue.offer(span)
        if (refusal != null) ledger.dropped(1L, refusal)
        if (refusal == DropReason.QueueFull) refused += 1L
        if (refusal == DropReason.QueueFull || queue.waiting >= batchSize) wakeUp()
    }

    /**
     * Returns the account of every span accepted so far; its points are spans.
     *
     * @return the account.
     * @since 3.1.0
     */
    public fun accounting(): ExportAccounting = ledger.accounting()

    /**
     * Sends every span that waits at the time of the call, for at most [timeout].
     *
     * @param timeout how long the flush may take.
     * @return the account after the flush.
     * @since 3.1.0
     */
    public suspend fun flush(timeout: Duration): ExportAccounting {
        val exported = withTimeoutOrNull(timeout) { exportWaiting() }
        if (exported == null) log.flushTimedOut(timeout)
        return accounting()
    }

    /**
     * Stops the exporter: it takes no further span, sends what it can within [timeout], then drops the rest with
     * [DropReason.ShutdownDeadline]. A span that ends later is dropped with the same reason. A flush that still runs is
     * waited for.
     *
     * @param timeout how long the shutdown may send.
     * @return the final account.
     * @since 3.1.0
     */
    public suspend fun shutdown(timeout: Duration): ExportAccounting {
        queue.close()
        worker.cancelAndJoin()
        withTimeoutOrNull(timeout) { exportWaiting() }
        val dropped = mutex.withLock { dropWaiting() }
        log.shutDown(dropped)
        return accounting()
    }

    /**
     * Shows the exporter, such as `SpanExporter(ExportAccounting(…))`.
     *
     * @return the exporter as text.
     * @since 3.1.0
     */
    override fun toString(): String = "SpanExporter(${accounting()})"

    private fun wakeUp() {
        val _ = wake.trySend(Unit)
    }

    private suspend fun exportContinuously(scope: CoroutineScope) {
        while (scope.isActive) {
            withTimeoutOrNull(interval) { wake.receive() }
            exportWaiting()
        }
    }

    private suspend fun exportWaiting() {
        mutex.withLock {
            reportRefused()
            var quota = queue.waiting
            var isWaiting = true
            while (isWaiting) {
                sendRequests()
                val taken = load(minOf(a = quota, b = batchSize.toLong()).toInt())
                quota -= taken
                isWaiting = taken > 0
            }
        }
    }

    private suspend fun sendRequests() {
        while (requests.isNotEmpty()) {
            sender.send(requests.first())
            requests.removeFirst()
            reportRefused()
        }
    }

    private fun load(maximum: Int): Int {
        queue.release(batch)
        batch = queue.take(maximum)
        if (batch.isNotEmpty()) requests.addAll(encoded(batch.map(WaitingSpan::span)))
        return batch.size
    }

    private fun encoded(spans: List<SpanRecord>): List<QueuedRequest> {
        val encoded = writer.write(spans)
        if (encoded.droppedSpans > 0) sender.drop(encoded.droppedSpans.toLong(), DropReason.TooLarge)
        log.exported(encoded.spans.toLong(), encoded.payloads.size)
        val counts = encoded.spansPerPayload.map(Int::toLong)
        return encoded.payloads.zip(counts, ::QueuedRequest)
    }

    private fun dropWaiting(): Long {
        val waiting = queue.take(Int.MAX_VALUE)
        val dropped = requests.sumOf(QueuedRequest::points) + waiting.size
        if (dropped > 0L) sender.drop(dropped, DropReason.ShutdownDeadline)
        requests.clear()
        queue.release(batch + waiting)
        batch = emptyList()
        reportRefused()
        return dropped
    }

    private fun reportRefused() {
        val count = refused.exchange(0L)
        if (count > 0L) sender.reportDropped(count, DropReason.QueueFull)
    }
}
