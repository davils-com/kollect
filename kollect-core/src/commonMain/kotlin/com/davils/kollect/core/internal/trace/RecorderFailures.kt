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

package com.davils.kollect.core.internal.trace

import com.davils.kollect.core.internal.log.TraceLog
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign

internal class RecorderFailures(private val log: TraceLog) {
    private val total: AtomicLong = AtomicLong(0L)
    private val reported: List<AtomicBoolean> = RecorderHook.entries.map { AtomicBoolean(false) }

    val count: Long get() = total.load()

    fun failed(hook: RecorderHook, instance: Any, cause: Throwable) {
        total += 1L
        val isFirst = reported[hook.ordinal].compareAndSet(expectedValue = false, newValue = true)
        if (isFirst) log.failed(hook, instance, cause)
    }
}
