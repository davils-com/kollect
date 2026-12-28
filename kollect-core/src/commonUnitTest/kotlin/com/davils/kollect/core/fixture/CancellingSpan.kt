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
package com.davils.kollect.core.fixture

import com.davils.kollect.core.trace.Span
import com.davils.kollect.core.trace.SpanContext
import com.davils.kollect.core.trace.SpanOutcome
import kotlin.coroutines.cancellation.CancellationException

private const val CANCELLED: String = "The span was cancelled"

internal object CancellingSpan : Span {
    override val context: SpanContext get() = throw CancellationException(CANCELLED)

    override fun event(name: String, attributes: Map<String, String>): Unit = throw CancellationException(CANCELLED)

    override fun attribute(key: String, value: String): Unit = throw CancellationException(CANCELLED)

    override fun end(outcome: SpanOutcome): Unit = throw CancellationException(CANCELLED)
}
