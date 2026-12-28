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

import com.davils.kollect.core.log.MetricLogging
import com.davils.kollect.otlp.internal.export.SecureEntropy
import com.davils.konfetti.core.bus.Entropy
import com.davils.kore.core.annotation.DavilsDsl
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Configures a [SpanExporter] while [spanExporter] builds it.
 *
 * @since 3.1.0
 */
@DavilsDsl
public class SpanExporterBuilder internal constructor() {
    /**
     * The longest time an ended span waits before the exporter sends it: every 5 seconds by default, at least every
     * second. The exporter sends earlier once [SpanExportLimits.maximumSpansPerPayload] spans wait.
     *
     * @since 3.1.0
     */
    public var interval: Duration = 5.seconds

    /**
     * The limits of the exporter; [SpanExportLimits.Default] by default.
     *
     * @since 3.1.0
     */
    public var limits: SpanExportLimits = SpanExportLimits.Default

    /**
     * The randomness of the jitter of retries; the secure randomness of Kore by default.
     *
     * @since 3.1.0
     */
    public var entropy: Entropy = SecureEntropy

    /**
     * Receives what the exporter does; [ExportObserver.None] by default. The points of its events are spans.
     *
     * @since 3.1.0
     */
    public var observer: ExportObserver = ExportObserver.None

    /**
     * Where the exporter logs, built with [com.davils.kollect.core.log.metricLogging]: [MetricLogging.None] by default,
     * which writes nothing.
     *
     * The exporter writes to the child `export` of the logger: its start and its shutdown, every encoded batch,
     * delivery, retry and drop, a failing transport, observer or entropy, a flush that timed out and, when it is built,
     * an entropy that is not the secure default. Spans dropped because the queue was full are written as one record
     * with their number when the exporter next works, never one by one.
     *
     * @since 3.1.0
     */
    public var logging: MetricLogging = MetricLogging.None
}
