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

import com.davils.kollect.otlp.internal.log.POINTS_KEY
import com.davils.kollect.otlp.internal.log.REJECTED_POINTS_KEY
import com.davils.kollect.otlp.internal.log.REJECTED_SPANS_KEY
import com.davils.kollect.otlp.internal.log.SPANS_KEY

internal enum class ExportSignal(
    val countKey: String,
    val rejectedKey: String,
    val encoded: String,
    val partiallyDelivered: String,
    val dropped: String,
    val shutDownWithLoss: String,
) {
    Metrics(
        countKey = POINTS_KEY,
        rejectedKey = REJECTED_POINTS_KEY,
        encoded = "An exporter encoded a snapshot",
        partiallyDelivered = "The receiver accepted a request and rejected some of its points",
        dropped = "An exporter dropped points",
        shutDownWithLoss = "An exporter shut down and dropped points",
    ),
    Traces(
        countKey = SPANS_KEY,
        rejectedKey = REJECTED_SPANS_KEY,
        encoded = "An exporter encoded spans",
        partiallyDelivered = "The receiver accepted a request and rejected some of its spans",
        dropped = "An exporter dropped spans",
        shutDownWithLoss = "An exporter shut down and dropped spans",
    ),
}
