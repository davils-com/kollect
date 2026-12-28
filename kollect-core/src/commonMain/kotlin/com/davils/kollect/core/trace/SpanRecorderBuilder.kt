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

package com.davils.kollect.core.trace

import com.davils.kollect.core.limit.SpanLimits
import com.davils.kollect.core.log.MetricLogging
import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.random.Entropy
import com.davils.kore.core.random.SecureEntropy

/**
 * Configures a [SpanRecorder] while [spanRecorder] builds it.
 *
 * @since 3.1.0
 */
@DavilsDsl
public class SpanRecorderBuilder internal constructor() {
    /**
     * Decides at the root of a trace whether it is recorded; [Sampler.Always] by default.
     *
     * @since 3.1.0
     */
    public var sampler: Sampler = Sampler.Always

    /**
     * The limits of a span; [SpanLimits.Default] by default.
     *
     * @since 3.1.0
     */
    public var limits: SpanLimits = SpanLimits.Default

    /**
     * Decides which attribute values are replaced by the redaction marker; [AttributeRedaction.Sensitive] by default.
     *
     * @since 3.1.0
     */
    public var redaction: AttributeRedaction = AttributeRedaction.Sensitive

    /**
     * The randomness of the ids; the secure randomness of Kore by default. Ids travel to other services, so a
     * predictable source belongs into tests only.
     *
     * @since 3.1.0
     */
    public var entropy: Entropy = SecureEntropy

    /**
     * Where the recorder logs, built with [com.davils.kollect.core.log.metricLogging]: [MetricLogging.None] by default,
     * which writes nothing.
     *
     * The recorder writes to the child `trace` of the logger: an entropy that is not the secure default when it is
     * built, and the first failure of its sampler, its redaction, its entropy and its sink. Spans and their attributes
     * are never logged.
     *
     * @since 3.1.0
     */
    public var logging: MetricLogging = MetricLogging.None
}
