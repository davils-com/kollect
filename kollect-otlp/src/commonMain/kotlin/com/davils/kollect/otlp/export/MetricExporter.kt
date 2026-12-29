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

@file:OptIn(DavilsInternal::class)

package com.davils.kollect.otlp.export

import com.davils.kollect.core.MeterRegistry
import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kollect.core.snapshot.Temporality
import com.davils.kollect.otlp.Resource
import com.davils.kollect.otlp.internal.OtlpWriter
import com.davils.kollect.otlp.internal.export.Backoff
import com.davils.kollect.otlp.internal.export.DeltaConverter
import com.davils.kollect.otlp.internal.export.ExportLedger
import com.davils.kollect.otlp.internal.export.ExportSignal
import com.davils.kollect.otlp.internal.export.QueuedRequest
import com.davils.kollect.otlp.internal.export.RequestSender
import com.davils.kollect.otlp.internal.export.RetryPolicy
import com.davils.kollect.otlp.internal.export.SecureEntropy
import com.davils.kollect.otlp.internal.log.ExportLog
import com.davils.kore.core.annotation.DavilsInternal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Sends the snapshots of a registry to an OTLP receiver at a fixed interval, through a [Transport] the application
 * chose; for processes that cannot be scraped, such as browser and desktop applications.
 *
 * The exporter runs one coroutine on the scope it was created with, chooses no dispatcher and starts no thread, so it
 * runs in a browser as well as on a server. It sends one request at a time. A request that fails in a way that may
 * pass is retried with exponential backoff and full jitter within [ExportLimits.maximumAttempts]; a throttled one
 * waits as long as the receiver asks, within [ExportLimits.maximumRetryAfter]. With cumulative temporality a newer
 * snapshot replaces requests that were not sent yet; with deltas the queue drops its oldest request when it is full.
 * Every point is accounted for in [accounting].
 *
 * Before 3.0.0 it was part of `kollect-core`, in the package `com.davils.kollect.core.export`.
 *
 * @since 1.0.0
 */
public class MetricExporter internal constructor(
    scope: CoroutineScope,
    private val registry: MeterRegistry,
    resource: Resource,
    transport: Transport,
    builder: ExporterBuilder,
) {
    private val limits: ExportLimits = builder.limits
    private val writer: OtlpWriter = OtlpWriter(resource, limits)
    private val isDelta: Boolean = builder.temporality == Temporality.Delta
    private val convert: (MetricsSnapshot) -> MetricsSnapshot = DeltaConverter()::convert.takeIf { isDelta } ?: { it }
    private val log: ExportLog = ExportLog(LogWriter(builder.logging), ExportSignal.Metrics)
    private val interval: Duration = maxOf(a = builder.interval, b = 1.seconds)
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
    private val mutex: Mutex = Mutex()
    private val queue: ArrayDeque<QueuedRequest> = ArrayDeque()
    private val worker: Job = scope.launch { exportPeriodically(this) }

    /**
     * The calls of the logger of [ExporterBuilder.logging] that threw; such a call never disturbs the export.
     *
     * @since 1.2.0
     */
    public val loggingFailures: Long get() = log.writer.failureCount

    init {
        log.started(interval, builder.temporality)
        if (builder.entropy !== SecureEntropy) log.insecureEntropy(builder.entropy)
    }

    /**
     * Returns the account of every point produced so far.
     *
     * @return the account.
     * @since 1.0.0
     */
    public fun accounting(): ExportAccounting = ledger.accounting()

    /**
     * Takes a snapshot now and sends it with every waiting request, for at most [timeout].
     *
     * @param timeout how long the flush may take.
     * @return the account after the flush.
     * @since 1.0.0
     */
    public suspend fun flush(timeout: Duration): ExportAccounting {
        val exported = withTimeoutOrNull(timeout) { exportOnce() }
        if (exported == null) log.flushTimedOut(timeout)
        return accounting()
    }

    /**
     * Stops the exporter: it takes a last snapshot and sends what it can within [timeout], then drops the rest with
     * [DropReason.ShutdownDeadline].
     *
     * @param timeout how long the shutdown may send.
     * @return the final account.
     * @since 1.0.0
     */
    public suspend fun shutdown(timeout: Duration): ExportAccounting {
        worker.cancelAndJoin()
        withTimeoutOrNull(timeout) { exportOnce() }
        val dropped = mutex.withLock {
            val pendingPoints = queue.sumOf(QueuedRequest::points)
            dropAll(DropReason.ShutdownDeadline)
            pendingPoints
        }
        log.shutDown(dropped)
        return accounting()
    }

    /**
     * Shows the exporter, such as `MetricExporter(ExportAccounting(…))`.
     *
     * @return the exporter as text.
     * @since 1.0.0
     */
    override fun toString(): String = "MetricExporter(${accounting()})"

    private suspend fun exportPeriodically(scope: CoroutineScope) {
        while (scope.isActive) {
            delay(interval)
            exportOnce()
        }
    }

    private suspend fun exportOnce() {
        mutex.withLock {
            enqueue(collected())
            drain()
        }
    }

    private fun collected(): List<QueuedRequest> {
        val snapshot = registry.snapshot()
        val converted = convert(snapshot)
        val batch = writer.write(converted)
        ledger.produced((batch.points + batch.droppedPoints).toLong())
        if (batch.droppedPoints > 0) sender.drop(batch.droppedPoints.toLong(), DropReason.TooLarge)
        log.exported(batch.points.toLong(), batch.payloads.size)
        return batch.payloads.zip(batch.pointsPerPayload) { payload, points -> QueuedRequest(payload, points.toLong()) }
    }

    private fun enqueue(requests: List<QueuedRequest>) {
        if (!isDelta) dropAll(DropReason.Superseded)
        queue.addAll(requests)
        while (queue.size > limits.maximumQueuedBatches) sender.drop(queue.removeFirst().points, DropReason.QueueFull)
    }

    private suspend fun drain() {
        while (queue.isNotEmpty()) {
            sender.send(queue.first())
            queue.removeFirst()
        }
    }

    private fun dropAll(reason: DropReason) {
        queue.forEach { request -> sender.drop(request.points, reason) }
        queue.clear()
    }
}
