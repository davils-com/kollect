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

package com.davils.kollect.core.internal.log

import com.davils.kollect.core.otlp.IngestRejection
import com.davils.kollect.core.otlp.IngestVerdict
import com.davils.kollect.core.otlp.Source

internal data class IngestRequest(
    val source: Source,
    val verdict: IngestVerdict,
    val bytes: Int,
    val accepted: Long,
    val rejected: Map<IngestRejection, Long>,
    val reason: String?,
)
