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

package com.davils.kollect.otlp.internal

internal object SpanFields {
    const val REQUEST_RESOURCE_SPANS: Int = 1
    const val RESOURCE_SPANS_RESOURCE: Int = 1
    const val RESOURCE_SPANS_SCOPE_SPANS: Int = 2
    const val SCOPE_SPANS_SCOPE: Int = 1
    const val SCOPE_SPANS_SPANS: Int = 2
    const val TRACE_ID: Int = 1
    const val SPAN_ID: Int = 2
    const val PARENT_SPAN_ID: Int = 4
    const val NAME: Int = 5
    const val KIND: Int = 6
    const val START: Int = 7
    const val END: Int = 8
    const val ATTRIBUTES: Int = 9
    const val DROPPED_ATTRIBUTES: Int = 10
    const val EVENTS: Int = 11
    const val DROPPED_EVENTS: Int = 12
    const val STATUS: Int = 15
    const val FLAGS: Int = 16
    const val EVENT_TIME: Int = 1
    const val EVENT_NAME: Int = 2
    const val EVENT_ATTRIBUTES: Int = 3
    const val EVENT_DROPPED_ATTRIBUTES: Int = 4
    const val STATUS_CODE: Int = 3
    const val STATUS_OK: Long = 1L
    const val STATUS_ERROR: Long = 2L
    const val KIND_INTERNAL: Long = 1L
    const val KIND_SERVER: Long = 2L
    const val KIND_CLIENT: Long = 3L
    const val KIND_PRODUCER: Long = 4L
    const val KIND_CONSUMER: Long = 5L
    const val FLAG_SAMPLED: Int = 0x1
    const val FLAG_HAS_REMOTE: Int = 0x100
    const val FLAG_REMOTE: Int = 0x200
}
