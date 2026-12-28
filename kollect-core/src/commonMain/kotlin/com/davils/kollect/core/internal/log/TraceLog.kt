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

import com.davils.kollect.core.internal.trace.RecorderHook
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

private const val INSECURE_ENTROPY: String = "A span recorder does not use the secure entropy of the platform"

internal class TraceLog(val writer: LogWriter) {
    private val trace: Logger = writer.child("trace")

    fun failed(hook: RecorderHook, instance: Any, cause: Throwable) {
        writer.write(trace, LogLevel.Warn) {
            hookFailure(instance, cause, writer.settings)
            hook.message
        }
    }

    fun insecureEntropy(entropy: Any) {
        writer.write(trace, LogLevel.Warn) {
            field(name = HOOK_TYPE_KEY, value = entropy::class.logName)
            INSECURE_ENTROPY
        }
    }
}
