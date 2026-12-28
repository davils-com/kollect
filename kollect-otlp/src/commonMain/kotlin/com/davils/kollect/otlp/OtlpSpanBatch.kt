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

package com.davils.kollect.otlp

import com.davils.kollect.core.Payload
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.immutableList

/**
 * The OTLP requests a list of spans was encoded into.
 *
 * @param payloads the requests.
 * @property spans the spans the requests carry.
 * @property droppedSpans the spans left out because a single one would not fit into one request.
 * @param spansPerPayload the spans of each request.
 * @since 3.1.0
 */
public class OtlpSpanBatch internal constructor(
    payloads: List<Payload>,
    public val spans: Int,
    public val droppedSpans: Int,
    internal val spansPerPayload: List<Int>,
) {
    /**
     * The requests, each an `ExportTraceServiceRequest` in Protocol Buffers within the limits it was encoded with.
     *
     * @since 3.1.0
     */
    public val payloads: List<Payload> = payloads.immutableList()

    /**
     * Shows the batch, such as `OtlpSpanBatch(2 requests, 612 spans, 0 dropped)`.
     *
     * @return the batch as text.
     * @since 3.1.0
     */
    override fun toString(): String = "OtlpSpanBatch(${payloads.size} requests, $spans spans, $droppedSpans dropped)"
}
