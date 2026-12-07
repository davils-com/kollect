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

package com.davils.kollect.core.siem

import com.davils.kollect.core.exposition.LabelRedaction
import com.davils.kollect.core.limit.ExpositionLimits
import com.davils.kollect.core.log.MetricLogging
import com.davils.kore.core.annotation.DavilsDsl

/**
 * Configures a [SiemEncoder] while [siemEncoder] builds it.
 *
 * @since 2.1.0
 */
@DavilsDsl
public class SiemEncoderBuilder internal constructor() {
    /**
     * The device the records claim to come from. It has no default: [siemEncoder] throws [IllegalStateException] while
     * it is null.
     *
     * @since 2.1.0
     */
    public var device: Device? = null

    /**
     * The limits of every snapshot encoding; [ExpositionLimits.Default] by default. They apply to snapshots only:
     * events and ingestions are bounded by construction, since their caller text is cut to 256 characters.
     *
     * @since 2.1.0
     */
    public var limits: ExpositionLimits = ExpositionLimits.Default

    /**
     * Which label values are redacted; [LabelRedaction.Sensitive] by default.
     *
     * @since 2.1.0
     */
    public var redaction: LabelRedaction = LabelRedaction.Sensitive

    /**
     * Where the encoder logs, built with [com.davils.kollect.core.log.metricLogging]: [MetricLogging.None] by default,
     * which writes nothing. Label values never reach the log.
     *
     * @since 2.1.0
     */
    public var logging: MetricLogging = MetricLogging.None
}
