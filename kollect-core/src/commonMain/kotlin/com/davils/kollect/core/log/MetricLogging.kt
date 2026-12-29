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

import com.davils.kollect.core.MetricViolationCodes
import com.davils.kollect.core.name.MetricName
import com.davils.kore.core.failure.isolated
import com.davils.kore.core.validation.Validatable
import com.davils.kore.core.validation.ValidationScope
import com.davils.kore.kheck.Logger

/**
 * The validated logging settings of a registry, an exporter, an ingestion, a health registry, an exposition, a SIEM
 * encoder or a span recorder, built by [metricLogging].
 *
 * A component writes what happens in it to the children of [logger]: `registry`, `binders`, `export`, `ingest`,
 * `health`, `exposition`, `siem` and `trace`. Values of meters, label values, spans, payloads and the bodies of
 * requests are never logged.
 * The ids of ingestion sources and the messages of failures reach the log only when the matching setting asks for
 * them. Nothing is logged per measurement: the paths that record values only count, and one record per snapshot,
 * request, exposition or export cycle carries the counts.
 *
 * The silenced prefixes are valid metric names, at most [MAXIMUM_SILENCED] of them. A family whose name is a
 * silenced prefix, or starts with one followed by a dot, keeps its declaration, removal, refusal, overflow, failed
 * reads and refused expositions out of the log.
 *
 * @property logger the logger of the component; [Logger.None] writes nothing.
 * @property failures how much of failures the log shows.
 * @property areSourcesLogged whether the log of an ingestion shows the ids of its sources.
 * @property silenced the prefixes of the families that are never logged.
 * @since 1.2.0
 */
public class MetricLogging internal constructor(
    public val logger: Logger,
    public val failures: FailureLogging,
    public val areSourcesLogged: Boolean,
    public val silenced: Set<String>,
) : Validatable {
    private val fields: List<Any>
        get() = listOf(logger, failures, areSourcesLogged, silenced)

    private val loggerName: String
        get() = isolated { logger.name.toString() }.getOrDefault(UNNAMED)

    /**
     * Checks the silenced prefixes and their count.
     *
     * @receiver the validation that collects the violations.
     * @since 1.2.0
     */
    override fun ValidationScope.validate() {
        if (silenced.size > MAXIMUM_SILENCED) {
            fail(
                ::silenced,
                "silence ${silenced.size} prefixes, but at most $MAXIMUM_SILENCED",
                MetricViolationCodes.ABOVE_HARD_LIMIT,
            )
        }
        val isEveryNameValid = silenced.all { prefix -> MetricName.ofOrNull(prefix) != null }
        if (isEveryNameValid) return
        fail(::silenced, "must hold valid metric names", MetricViolationCodes.INVALID_NAME)
    }

    /**
     * Tells whether [other] holds the same settings.
     *
     * @param other the object to compare with.
     * @return true if [other] holds the same settings.
     * @since 1.2.0
     */
    override fun equals(other: Any?): Boolean = other is MetricLogging && fields == other.fields

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 1.2.0
     */
    override fun hashCode(): Int = fields.hashCode()

    /**
     * Shows the settings with the name of the logger and the number of silenced prefixes.
     *
     * @return the settings as text.
     * @since 1.2.0
     */
    override fun toString(): String =
        "MetricLogging(logger=$loggerName, failures=$failures, areSourcesLogged=$areSourcesLogged, " +
            "silenced=${silenced.size})"

    /**
     * The defaults and the bounds of the settings.
     *
     * @since 1.2.0
     */
    public companion object {
        internal const val KHECK_PREFIX: String = "kheck.logging"

        private const val UNNAMED: String = "?"

        /**
         * The most prefixes one setting silences.
         *
         * @since 1.2.0
         */
        public const val MAXIMUM_SILENCED: Int = 64

        /**
         * The settings of a component that sets none: it writes nothing.
         *
         * @since 1.2.0
         */
        public val None: MetricLogging = MetricLogging(
            logger = Logger.None,
            failures = FailureLogging.Type,
            areSourcesLogged = false,
            silenced = setOf(KHECK_PREFIX),
        )
    }
}
