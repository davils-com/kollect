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
import com.davils.kollect.core.snapshot.Temporality
import com.davils.kollect.otlp.internal.export.SecureEntropy
import com.davils.konfetti.core.bus.Entropy
import com.davils.kore.core.annotation.DavilsDsl
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Configures a [MetricExporter] while [metricExporter] builds it.
 *
 * Before 3.0.0 it was part of `kollect-core`, in the package `com.davils.kollect.core.export`.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class ExporterBuilder internal constructor() {
    /**
     * How often the exporter takes a snapshot and sends it: every 30 seconds by default, at least every second.
     *
     * @since 1.0.0
     */
    public var interval: Duration = 30.seconds

    /**
     * Whether counters and histograms are sent cumulative or as deltas; [Temporality.Cumulative] by default, which
     * survives lost requests and lets a newer snapshot replace an unsent one.
     *
     * @since 1.0.0
     */
    public var temporality: Temporality = Temporality.Cumulative

    /**
     * The limits of the exporter; [ExportLimits.Default] by default.
     *
     * @since 1.0.0
     */
    public var limits: ExportLimits = ExportLimits.Default

    /**
     * The randomness of the jitter of retries; the secure randomness of Kore by default.
     *
     * @since 1.0.0
     */
    public var entropy: Entropy = SecureEntropy

    /**
     * Receives what the exporter does; [ExportObserver.None] by default.
     *
     * @since 1.0.0
     */
    public var observer: ExportObserver = ExportObserver.None

    /**
     * Where the exporter logs, built with [com.davils.kollect.core.log.metricLogging]: [MetricLogging.None] by default,
     * which writes nothing.
     *
     * The exporter writes to the child `export` of the logger: its start and its shutdown, every encoded snapshot,
     * delivery, retry and drop, a failing transport, observer or entropy, a flush that timed out and, when it is built,
     * an entropy that is not the secure default. Records about a request are written once per request, never per point.
     *
     * @since 1.2.0
     */
    public var logging: MetricLogging = MetricLogging.None
}
