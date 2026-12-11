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

package com.davils.kollect.core.internal.log

import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val BOUND: String = "A binder was bound to the registry"
private const val CLOSED: String = "A binder was closed"
private const val REFUSED: String = "A metered dispatcher could not dispatch a task"
private const val JOB_ENDED: String = "A watched job ended"
private const val TRACER_FAILED: String = "A tracer could not start a span; its later failures are not logged"
private const val SPAN_FAILED: String = "A span of a tracer failed; later failures of its spans are not logged"
private const val COLLECTION_FAILED: String = "The duration of a garbage collection could not be recorded"

internal const val BUS_BINDER: String = "bus"
internal const val JVM_BINDER: String = "jvm"
internal const val DISPATCHER_BINDER: String = "dispatcher"
internal const val JOBS_BINDER: String = "jobs"
internal const val TRACER_BINDER: String = "tracer"

private const val FAILED_OUTCOME: String = "failed"

internal class BinderLog(private val writer: LogWriter) {
    private val binders: Logger = writer.child("binders")

    fun bound(binder: String, families: Int) {
        writer.write(binders, LogLevel.Info) {
            field(name = BINDER_KEY, value = binder)
            field(name = FAMILIES_KEY, value = families)
            BOUND
        }
    }

    fun closed(binder: String) {
        writer.write(binders, LogLevel.Info) {
            field(name = BINDER_KEY, value = binder)
            CLOSED
        }
    }

    fun refused(dispatcher: String) {
        writer.write(binders, LogLevel.Warn) {
            field(name = DISPATCHER_KEY, value = dispatcher)
            REFUSED
        }
    }

    fun jobEnded(monitor: String, outcome: String) {
        val level = LogLevel.Debug.takeIf { outcome == FAILED_OUTCOME } ?: LogLevel.Trace
        writer.write(binders, level) {
            field(name = MONITOR_KEY, value = monitor)
            field(name = OUTCOME_KEY, value = outcome)
            JOB_ENDED
        }
    }

    fun tracerFailed(tracer: Any, cause: Throwable) {
        writer.write(binders, LogLevel.Warn) {
            hookFailure(tracer, cause, writer.settings)
            TRACER_FAILED
        }
    }

    fun spanFailed(span: Any, cause: Throwable) {
        writer.write(binders, LogLevel.Warn) {
            hookFailure(span, cause, writer.settings)
            SPAN_FAILED
        }
    }

    fun collectionFailed(cause: Throwable) {
        writer.write(binders, LogLevel.Warn) {
            failure(cause, writer.settings)
            COLLECTION_FAILED
        }
    }
}
