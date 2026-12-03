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

import com.davils.kollect.core.internal.log.BinderLog
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

internal class TraceFailures(private val log: BinderLog) {
    private val tracerReported: AtomicBoolean = AtomicBoolean(false)
    private val spanReported: AtomicBoolean = AtomicBoolean(false)

    fun tracerFailed(tracer: Any, cause: Throwable) {
        if (tracerReported.compareAndSet(expectedValue = false, newValue = true)) log.tracerFailed(tracer, cause)
    }

    fun spanFailed(span: Any, cause: Throwable) {
        if (spanReported.compareAndSet(expectedValue = false, newValue = true)) log.spanFailed(span, cause)
    }
}
