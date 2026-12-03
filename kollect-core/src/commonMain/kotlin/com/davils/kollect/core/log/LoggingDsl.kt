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

package com.davils.kollect.core.log

/**
 * Builds the logging settings of a component of kollect, which a builder takes as its `logging`, such as
 * `meterRegistry { logging = metricLogging { logger = engine.logger("metrics") } }`.
 *
 * One setting may serve several components; each makes its own child loggers from it.
 *
 * @param configure sets the logger and the options.
 * @return the validated settings.
 * @throws com.davils.kore.core.validation.report.ValidationException if a silenced prefix is no valid metric name or
 * more than [MetricLogging.MAXIMUM_SILENCED] prefixes are silenced.
 * @since 1.2.0
 */
public fun metricLogging(configure: MetricLoggingBuilder.() -> Unit): MetricLogging {
    val builder = MetricLoggingBuilder()
    builder.configure()
    return builder.build()
}
