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

import com.davils.kore.core.annotation.DavilsDsl
import com.davils.kore.core.dsl.ValidatingBuilder
import com.davils.kore.kheck.Logger

/**
 * Builds the logging settings of a component of kollect, in [metricLogging].
 *
 * Everything is safe by default: the logger is [Logger.None], failures are shown by their type only and the ids of
 * ingestion sources are not shown. The families below `kheck.logging` are silenced by default, because kheck feeds
 * its own telemetry into a registry of kollect, and a registry that logs about them would log about its logging.
 *
 * A builder is not thread-safe; it is used once, while the settings are built.
 *
 * @since 1.2.0
 */
@DavilsDsl
public class MetricLoggingBuilder internal constructor() : ValidatingBuilder<MetricLogging>() {
    private val silencedPrefixes: MutableSet<String> = linkedSetOf(MetricLogging.KHECK_PREFIX)

    override val subject: String get() = "logging"

    /**
     * The logger the component writes to, usually one the application takes from its kheck engine: [Logger.None] by
     * default.
     *
     * A component makes its child loggers once, when it is built, and calls the logger on the threads of its callers,
     * never under a lock of its own; a logger that throws is contained and counted in the `loggingFailures` of the
     * component.
     *
     * @since 1.2.0
     */
    public var logger: Logger = Logger.None
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * How much of failures the log shows: [FailureLogging.Type] by default.
     *
     * @since 1.2.0
     */
    public var failures: FailureLogging = FailureLogging.Type
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Whether the log of an ingestion shows the ids of its sources: false by default. A source names a tenant or a
     * client of the application, so this is an opt-in.
     *
     * @since 1.2.0
     */
    public var areSourcesLogged: Boolean = false
        set(value) {
            checkOpen()
            field = value
        }

    /**
     * Never logs the families named [prefix] or below it, such as `http.server` for `http.server.request_duration`.
     * An invalid name is reported when the settings are built.
     *
     * @param prefix the prefix, a metric name.
     * @since 1.2.0
     */
    public fun silence(prefix: String) {
        checkOpen()
        silencedPrefixes += prefix
    }

    /**
     * Logs the families named [prefix] or below it again, such as `kheck.logging`, which is silenced by default.
     *
     * @param prefix the prefix, a metric name.
     * @since 1.2.0
     */
    public fun unsilence(prefix: String) {
        checkOpen()
        silencedPrefixes -= prefix
    }

    override fun assemble(): MetricLogging = MetricLogging(
        logger = logger,
        failures = failures,
        areSourcesLogged = areSourcesLogged,
        silenced = buildSet { addAll(silencedPrefixes) },
    )
}
