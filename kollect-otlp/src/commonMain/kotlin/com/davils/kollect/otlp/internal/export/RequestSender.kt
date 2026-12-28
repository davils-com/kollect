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

package com.davils.kollect.otlp.internal.export

import com.davils.kollect.otlp.export.Delivery
import com.davils.kollect.otlp.export.DropReason
import com.davils.kollect.otlp.export.ExportEvent
import com.davils.kollect.otlp.export.ExportObserver
import com.davils.kollect.otlp.export.Transport
import com.davils.kollect.otlp.internal.log.ExportLog
import com.davils.kore.core.failure.attempted
import com.davils.kore.core.failure.isolated
import kotlinx.coroutines.delay
import kotlin.time.Duration

internal class RequestSender(
    private val transport: Transport,
    private val retries: RetryPolicy,
    private val ledger: ExportLedger,
    private val log: ExportLog,
    private val observer: ExportObserver,
) {
    suspend fun send(request: QueuedRequest) {
        var attempt = 0
        var isSettled = false
        while (!isSettled) {
            attempt += 1
            val sent = attempted { transport.send(request.payload) }
            sent.onFailure { cause -> log.transportFailed(transport, attempt, cause) }
            val delivery = sent.getOrNull() ?: Delivery.Retryable
            isSettled = settled(request, delivery, attempt)
        }
    }

    fun drop(points: Long, reason: DropReason) {
        ledger.dropped(points, reason)
        reportDropped(points, reason)
    }

    fun reportDropped(points: Long, reason: DropReason) {
        log.dropped(points, reason)
        notify(ExportEvent.Dropped(points, reason))
    }

    private suspend fun settled(request: QueuedRequest, delivery: Delivery, attempt: Int): Boolean {
        val wait = when (delivery) {
            is Delivery.Accepted -> null.also { deliver(request, delivery.rejectedPoints) }
            is Delivery.Rejected -> null.also { drop(request.points, DropReason.Rejected) }
            is Delivery.Retryable -> retries.delayOf(attempt)
            is Delivery.Throttled -> retries.throttledDelayOf(attempt, delivery.retryAfter)
        }
        if (wait == null) return true
        return retried(request, attempt, wait)
    }

    private suspend fun retried(request: QueuedRequest, attempt: Int, wait: Duration): Boolean {
        val isExhausted = retries.isExhausted(attempt)
        if (isExhausted) drop(request.points, DropReason.RetriesExhausted)
        if (isExhausted) return true
        log.retrying(attempt, wait)
        notify(ExportEvent.Retrying(attempt, wait))
        delay(wait)
        return false
    }

    private fun deliver(request: QueuedRequest, rejectedPoints: Long) {
        ledger.delivered(request.points, rejectedPoints)
        val refused = rejectedPoints.coerceIn(minimumValue = 0L, maximumValue = request.points)
        log.delivered(points = request.points, rejectedPoints = refused)
        notify(ExportEvent.Delivered(points = request.points, rejectedPoints = refused))
    }

    private fun notify(event: ExportEvent) {
        isolated { observer.observe(event) }.onFailure { cause -> log.observerFailed(observer, cause) }
    }
}
