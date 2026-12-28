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

package com.davils.kollect.core.trace

import com.davils.kollect.core.internal.log.LogWriter
import com.davils.kollect.core.internal.log.TraceLog
import com.davils.kollect.core.internal.trace.RecordedSpan
import com.davils.kollect.core.internal.trace.RecorderFailures
import com.davils.kollect.core.internal.trace.RecorderHook
import com.davils.kollect.core.internal.trace.SpanIds
import com.davils.kollect.core.internal.trace.SpanOrigin
import com.davils.kollect.core.internal.trace.SpanRules
import com.davils.kollect.core.internal.trace.UnsampledSpan
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.random.SecureEntropy
import kotlin.time.Clock
import kotlin.time.TimeSource

/**
 * A [Tracer] of kollect's own: it gives every span an id, links it to its parent, decides at the root of a trace
 * whether it is recorded and hands every recorded span to a [SpanSink] once it ended.
 *
 * A span started without a parent begins a new trace, which the [SpanRecorderBuilder.sampler] decides about. A span
 * started with a parent belongs to the trace of the parent and inherits its decision, whether the parent is a span of
 * this process or came from another service. A span of a trace that is not recorded still has a context, so the
 * decision travels on, but stores nothing.
 *
 * What a span stores is bounded by [com.davils.kollect.core.limit.SpanLimits]. An attribute whose key does not follow
 * the grammar of a [com.davils.kollect.core.name.LabelKey], whose value is too long or holds control characters or lone
 * surrogates, or that is one too many is left out and counted in the span; an event with an invalid name or one too
 * many likewise. Setting a key again replaces its value. Values of keys the [SpanRecorderBuilder.redaction] covers are
 * replaced by `****` before they are stored.
 *
 * The recorder and its spans are safe for concurrent use. It keeps no list of the spans that are open, so a span that
 * is never ended is never handed to the sink and is freed with its last reference. Nothing the recorder calls, neither
 * the sampler, the redaction, the entropy, the sink nor the logger, can make a span fail.
 *
 * @since 3.1.0
 */
public class SpanRecorder internal constructor(
    private val sink: SpanSink,
    private val clock: Clock,
    private val timeSource: TimeSource,
    builder: SpanRecorderBuilder,
) : Tracer {
    private val sampler: Sampler = builder.sampler
    private val log: TraceLog = TraceLog(LogWriter(builder.logging))
    private val hooks: RecorderFailures = RecorderFailures(log)
    private val ids: SpanIds = SpanIds(builder.entropy, hooks)
    private val rules: SpanRules = SpanRules(builder.limits, builder.redaction, hooks)

    /**
     * The calls of the sampler, the redaction, the entropy and the sink that threw. A sink that threw lost its span;
     * the others were replaced by their safe answer: not recorded, redacted and the secure entropy of the platform.
     *
     * @since 3.1.0
     */
    public val failures: Long get() = hooks.count

    /**
     * The calls of the logger of [SpanRecorderBuilder.logging] that threw; such a call never disturbs a span.
     *
     * @since 3.1.0
     */
    public val loggingFailures: Long get() = log.writer.failureCount

    init {
        if (builder.entropy !== SecureEntropy) log.insecureEntropy(builder.entropy)
    }

    /**
     * Starts a span of [operation] that begins a new trace.
     *
     * @param operation the name of the operation; an invalid one is recorded as [SpanRecord.INVALID_OPERATION].
     * @param kind the role of the span.
     * @return the span, whose [Span.context] is never null.
     * @since 3.1.0
     */
    override fun start(operation: String, kind: SpanKind): Span = start(operation, kind, null)

    /**
     * Starts a span of [operation] as a child of [parent].
     *
     * @param operation the name of the operation; an invalid one is recorded as [SpanRecord.INVALID_OPERATION].
     * @param kind the role of the span.
     * @param parent the parent, or null to begin a new trace.
     * @return the span, whose [Span.context] is never null.
     * @since 3.1.0
     */
    override fun start(operation: String, kind: SpanKind, parent: SpanContext?): Span {
        val context = parent?.let(::childOf) ?: rootOf(operation, kind)
        if (!context.isSampled) return UnsampledSpan(context)
        val origin = SpanOrigin(
            context = context,
            parent = parent,
            operation = rules.operationOf(operation),
            kind = kind,
            start = clock.now(),
            mark = timeSource.markNow(),
        )
        return RecordedSpan(origin, rules, ::deliver)
    }

    /**
     * Shows the recorder, such as `SpanRecorder(failures=0)`.
     *
     * @return the recorder as text.
     * @since 3.1.0
     */
    override fun toString(): String = "SpanRecorder(failures=$failures)"

    private fun childOf(parent: SpanContext): SpanContext = SpanContext(
        traceId = parent.traceId,
        spanId = ids.spanId(),
        isSampled = parent.isSampled,
    )

    private fun rootOf(operation: String, kind: SpanKind): SpanContext {
        val traceId = ids.traceId()
        return SpanContext(
            traceId = traceId,
            spanId = ids.spanId(),
            isSampled = isSampled(traceId, operation, kind),
        )
    }

    private fun isSampled(traceId: TraceId, operation: String, kind: SpanKind): Boolean {
        val decided = isolated { sampler.isSampled(traceId, operation, kind) }
        return decided.getOrElse { cause ->
            hooks.failed(hook = RecorderHook.Sampler, instance = sampler, cause = cause)
            false
        }
    }

    private fun deliver(span: SpanRecord) {
        val delivered = isolated { sink.accept(span) }
        delivered.onFailure { cause -> hooks.failed(hook = RecorderHook.Sink, instance = sink, cause = cause) }
    }
}
