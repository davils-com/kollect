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

package com.davils.kollect.core.internal.log

import com.davils.kollect.core.internal.platform.Striped
import com.davils.kollect.core.internal.platform.stripedCounter
import com.davils.kollect.core.log.MetricLogging
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.failure.isolated
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.log
import com.davils.kore.kheck.record.LogEventBuilder

private const val SEPARATOR: Char = '.'

/**
 * Writes the log records of one component of kollect, contains every failure of the logger and counts it.
 * Internal to the kollect modules: it may change in any release.
 *
 * A writer is safe for concurrent use.
 *
 * @property settings the logging settings of the component.
 * @since 3.0.0
 */
@DavilsInternal
public class LogWriter(public val settings: MetricLogging) {
    private val silenced: List<String> = settings.silenced.sorted()

    private val failures: Striped = stripedCounter()

    /**
     * Whether the settings name a logger at all.
     *
     * @since 3.0.0
     */
    public val isActive: Boolean = settings.logger !== Logger.None

    /**
     * How often the logger failed.
     *
     * @since 3.0.0
     */
    public val failureCount: Long get() = failures.sum

    /**
     * Makes the child logger of a category, or `Logger.None` if the logger fails to.
     *
     * @param name the name of the child.
     * @return the child logger.
     * @since 3.0.0
     */
    public fun child(name: String): Logger {
        val created = isolated { settings.logger.child(name) }
        return created.getOrElse {
            failures.add(1L)
            Logger.None
        }
    }

    /**
     * Asks a logger whether a level is enabled; a failing logger counts as disabled.
     *
     * @param logger the logger.
     * @param level the level.
     * @return whether records of the level are wanted.
     * @since 3.0.0
     */
    public fun isEnabled(logger: Logger, level: LogLevel): Boolean {
        val enabled = isolated { logger.isEnabled(level) }
        return enabled.getOrElse {
            failures.add(1L)
            false
        }
    }

    /**
     * Tells whether the settings silence the records about a family.
     *
     * @param family the name of the family.
     * @return whether a silenced prefix covers the family.
     * @since 3.0.0
     */
    public fun isSilenced(family: String): Boolean = silenced.any { prefix -> isWithin(family, prefix) }

    /**
     * Writes one record, containing and counting a failure of the logger.
     *
     * @param logger the logger.
     * @param level the level of the record.
     * @param event builds the fields and returns the message; it runs only if the level is enabled.
     * @since 3.0.0
     */
    public inline fun write(logger: Logger, level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        isolated { logger.log(level, event) }.onFailure { countFailure() }
    }

    /**
     * Writes one record about a family unless the settings silence it, containing and counting a failure of the logger.
     *
     * @param family the name of the family.
     * @param logger the logger.
     * @param level the level of the record.
     * @param event builds the fields and returns the message; it runs only if the level is enabled.
     * @since 3.0.0
     */
    public inline fun writeAbout(
        family: String,
        logger: Logger,
        level: LogLevel,
        crossinline event: LogEventBuilder.() -> String,
    ) {
        val written = isolated {
            val isWanted = logger.isEnabled(level) && !isSilenced(family)
            if (isWanted) logger.log(level, event)
        }
        written.onFailure { countFailure() }
    }

    @PublishedApi
    internal fun countFailure() {
        failures.add(1L)
    }

    private fun isWithin(family: String, prefix: String): Boolean {
        if (!family.startsWith(prefix)) return false
        return family.length == prefix.length || family[prefix.length] == SEPARATOR
    }
}
