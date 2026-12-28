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

package com.davils.kollect.otlp.export

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import kotlin.time.Duration

/**
 * Builds [SpanExportLimits]; every property starts from the limits [spanExportLimits] starts from.
 *
 * @since 3.1.0
 */
@DavilsDsl
public class SpanExportLimitsBuilder internal constructor() : ValidatingBuilder<SpanExportLimits>() {
    override val subject: String get() = "span export limits"

    /**
     * See [SpanExportLimits.maximumQueuedSpans].
     *
     * @since 3.1.0
     */
    public var maximumQueuedSpans: Int = SpanExportLimits.DEFAULT_QUEUED_SPANS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanExportLimits.maximumQueuedBytes].
     *
     * @since 3.1.0
     */
    public var maximumQueuedBytes: Int = SpanExportLimits.DEFAULT_QUEUED_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanExportLimits.maximumPayloadBytes].
     *
     * @since 3.1.0
     */
    public var maximumPayloadBytes: Int = SpanExportLimits.DEFAULT_PAYLOAD_BYTES
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanExportLimits.maximumSpansPerPayload].
     *
     * @since 3.1.0
     */
    public var maximumSpansPerPayload: Int = SpanExportLimits.DEFAULT_SPANS_PER_PAYLOAD
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanExportLimits.maximumAttempts].
     *
     * @since 3.1.0
     */
    public var maximumAttempts: Int = SpanExportLimits.DEFAULT_ATTEMPTS
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanExportLimits.maximumBackoff].
     *
     * @since 3.1.0
     */
    public var maximumBackoff: Duration = SpanExportLimits.DEFAULT_BACKOFF
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * See [SpanExportLimits.maximumRetryAfter].
     *
     * @since 3.1.0
     */
    public var maximumRetryAfter: Duration = SpanExportLimits.DEFAULT_RETRY_AFTER
        set(value) {
            checkOpen()
            field = value
        }

    internal fun from(base: SpanExportLimits) {
        maximumQueuedSpans = base.maximumQueuedSpans
        maximumQueuedBytes = base.maximumQueuedBytes
        maximumPayloadBytes = base.maximumPayloadBytes
        maximumSpansPerPayload = base.maximumSpansPerPayload
        maximumAttempts = base.maximumAttempts
        maximumBackoff = base.maximumBackoff
        maximumRetryAfter = base.maximumRetryAfter
    }

    override fun assemble(): SpanExportLimits = SpanExportLimits(this)
}

/**
 * Builds validated limits of the export of spans that start from [base] and change what [configure] sets.
 *
 * @param base the limits every property starts from; [SpanExportLimits.Default] by default.
 * @param configure sets the limits that differ from [base].
 * @return the limits.
 * @throws com.davils.kore.core.validation.report.ValidationException if a limit is below 1, not positive or above its
 *   hard ceiling.
 * @since 3.1.0
 */
public fun spanExportLimits(
    base: SpanExportLimits = SpanExportLimits.Default,
    configure: SpanExportLimitsBuilder.() -> Unit,
): SpanExportLimits {
    val builder = SpanExportLimitsBuilder()
    builder.from(base)
    builder.configure()
    return builder.build()
}
