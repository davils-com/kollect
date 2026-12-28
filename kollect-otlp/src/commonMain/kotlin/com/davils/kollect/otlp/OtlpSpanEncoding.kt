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

package com.davils.kollect.otlp

import com.davils.kollect.core.trace.SpanRecord
import com.davils.kollect.otlp.export.SpanExportLimits
import com.davils.kollect.otlp.internal.SpanWriter

/**
 * Encodes [spans] as OTLP requests in Protocol Buffers, `application/x-protobuf`, for an application to send to the
 * traces endpoint of an OTLP receiver, such as `/v1/traces` of the OpenTelemetry Collector, with its own transport.
 *
 * Every span carries its ids, its parent, whether the parent is remote, its kind, times, attributes and events, the
 * counts of what its limits left out and the status `STATUS_CODE_OK` or `STATUS_CODE_ERROR`. Attributes are written
 * as strings, as the recorder stored them. The requests stay within [SpanExportLimits.maximumPayloadBytes] and
 * [SpanExportLimits.maximumSpansPerPayload]; a span that does not fit into a request of its own is left out and
 * counted. The encoding is deterministic.
 *
 * @param spans the ended spans.
 * @param resource the resource of the process.
 * @param limits the limits of the requests.
 * @return the requests.
 * @since 3.1.0
 */
public fun encodeOtlp(
    spans: List<SpanRecord>,
    resource: Resource,
    limits: SpanExportLimits = SpanExportLimits.Default,
): OtlpSpanBatch = SpanWriter(resource, limits).write(spans)
