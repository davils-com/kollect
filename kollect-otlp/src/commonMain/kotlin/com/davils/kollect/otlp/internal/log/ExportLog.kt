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

package com.davils.kollect.otlp.internal.log

import com.davils.kollect.core.internal.log.HOOK_TYPE_KEY
import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.core.internal.log.TIMEOUT_KEY
import com.davils.kollect.core.internal.log.hookFailure
import com.davils.kollect.core.internal.log.logName
import com.davils.kollect.core.snapshot.Temporality
import com.davils.kollect.otlp.export.DropReason
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import kotlin.time.Duration

private const val STARTED: String = "An exporter started"
private const val EXPORTED: String = "An exporter encoded a snapshot"
private const val DELIVERED: String = "An exporter delivered a request"
private const val PARTIALLY_DELIVERED: String = "The receiver accepted a request and rejected some of its points"
private const val RETRYING: String = "An exporter retries a request"
private const val TRANSPORT_FAILED: String = "The transport of an exporter failed"
private const val DROPPED: String = "An exporter dropped points"
private const val FLUSH_TIMED_OUT: String = "A flush of an exporter timed out"
private const val SHUT_DOWN: String = "An exporter shut down"
private const val SHUT_DOWN_WITH_LOSS: String = "An exporter shut down and dropped points"
private const val OBSERVER_FAILED: String = "The observer of an exporter failed"
private const val ENTROPY_FAILED: String = "The entropy of an exporter failed"
private const val INSECURE_ENTROPY: String = "An exporter does not use the secure entropy of the platform"

internal class ExportLog(val writer: LogWriter) {
    private val export: Logger = writer.child("export")

    fun started(interval: Duration, temporality: Temporality) {
        writer.write(export, LogLevel.Info) {
            duration(name = INTERVAL_KEY, value = interval)
            field(name = TEMPORALITY_KEY, value = temporality.name)
            STARTED
        }
    }

    fun exported(points: Long, requests: Int) {
        writer.write(export, LogLevel.Debug) {
            field(name = POINTS_KEY, value = points)
            field(name = REQUESTS_KEY, value = requests)
            EXPORTED
        }
    }

    fun delivered(points: Long, rejectedPoints: Long) {
        val isPartial = rejectedPoints > 0L
        val level = LogLevel.Warn.takeIf { isPartial } ?: LogLevel.Debug
        writer.write(export, level) {
            field(name = POINTS_KEY, value = points)
            field(name = REJECTED_POINTS_KEY, value = rejectedPoints)
            PARTIALLY_DELIVERED.takeIf { isPartial } ?: DELIVERED
        }
    }

    fun retrying(attempt: Int, delay: Duration) {
        writer.write(export, LogLevel.Info) {
            field(name = ATTEMPT_KEY, value = attempt)
            duration(name = DELAY_KEY, value = delay)
            RETRYING
        }
    }

    fun transportFailed(transport: Any, attempt: Int, cause: Throwable) {
        writer.write(export, LogLevel.Warn) {
            field(name = ATTEMPT_KEY, value = attempt)
            hookFailure(transport, cause, writer.settings)
            TRANSPORT_FAILED
        }
    }

    fun dropped(points: Long, reason: DropReason) {
        writer.write(export, levelOf(reason)) {
            field(name = POINTS_KEY, value = points)
            field(name = DROP_REASON_KEY, value = reason.name)
            DROPPED
        }
    }

    fun flushTimedOut(timeout: Duration) {
        writer.write(export, LogLevel.Warn) {
            duration(name = TIMEOUT_KEY, value = timeout)
            FLUSH_TIMED_OUT
        }
    }

    fun shutDown(dropped: Long) {
        val hasLoss = dropped > 0L
        val level = LogLevel.Warn.takeIf { hasLoss } ?: LogLevel.Info
        writer.write(export, level) {
            field(name = PENDING_KEY, value = dropped)
            SHUT_DOWN_WITH_LOSS.takeIf { hasLoss } ?: SHUT_DOWN
        }
    }

    fun observerFailed(observer: Any, cause: Throwable) {
        writer.write(export, LogLevel.Warn) {
            hookFailure(observer, cause, writer.settings)
            OBSERVER_FAILED
        }
    }

    fun entropyFailed(entropy: Any, cause: Throwable) {
        writer.write(export, LogLevel.Warn) {
            hookFailure(entropy, cause, writer.settings)
            ENTROPY_FAILED
        }
    }

    fun insecureEntropy(entropy: Any) {
        writer.write(export, LogLevel.Warn) {
            field(name = HOOK_TYPE_KEY, value = entropy::class.logName)
            INSECURE_ENTROPY
        }
    }

    private fun levelOf(reason: DropReason): LogLevel = when (reason) {
        DropReason.Superseded -> LogLevel.Info

        DropReason.QueueFull,
        DropReason.Rejected,
        DropReason.RetriesExhausted,
        DropReason.ShutdownDeadline,
        DropReason.TooLarge,
        -> LogLevel.Warn
    }
}
