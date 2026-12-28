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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.kollect.otlp.internal.export

import com.davils.kollect.core.trace.SpanRecord
import com.davils.kollect.otlp.export.DropReason
import com.davils.kollect.otlp.export.SpanExportLimits
import kotlinx.coroutines.channels.Channel
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.minusAssign
import kotlin.concurrent.atomics.plusAssign

internal class SpanQueue(limits: SpanExportLimits) {
    private val spans: Reservation = Reservation(limits.maximumQueuedSpans.toLong())
    private val bytes: Reservation = Reservation(limits.maximumQueuedBytes.toLong())
    private val channel: Channel<WaitingSpan> = Channel(Channel.UNLIMITED)
    private val queued: AtomicLong = AtomicLong(0L)

    val waiting: Long get() = queued.load()

    fun offer(span: SpanRecord): DropReason? {
        if (!spans.tryReserve(1L)) return DropReason.QueueFull
        val candidate = WaitingSpan(span)
        val refusal = refusalOf(candidate)
        if (refusal != null) spans.release(1L)
        return refusal
    }

    fun take(maximum: Int): List<WaitingSpan> {
        val received = generateSequence { channel.tryReceive().getOrNull() }
        val taken = received.take(maximum).toList()
        queued -= taken.size.toLong()
        return taken
    }

    fun release(settled: List<WaitingSpan>) {
        spans.release(settled.size.toLong())
        bytes.release(settled.sumOf(WaitingSpan::bytes))
    }

    fun close() {
        channel.close()
    }

    private fun refusalOf(candidate: WaitingSpan): DropReason? {
        if (!bytes.tryReserve(candidate.bytes)) return DropReason.QueueFull
        val isQueued = isQueued(candidate)
        if (!isQueued) bytes.release(candidate.bytes)
        return DropReason.ShutdownDeadline.takeIf { !isQueued }
    }

    private fun isQueued(candidate: WaitingSpan): Boolean {
        queued += 1L
        val isSent = channel.trySend(candidate).isSuccess
        if (!isSent) queued -= 1L
        return isSent
    }
}
