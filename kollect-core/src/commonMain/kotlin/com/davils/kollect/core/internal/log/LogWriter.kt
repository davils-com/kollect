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
import com.davils.kore.core.failure.isolated
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.log
import com.davils.kore.kheck.record.LogEventBuilder

private const val SEPARATOR: Char = '.'

internal class LogWriter(val settings: MetricLogging) {
    private val silenced: List<String> = settings.silenced.sorted()

    private val failures: Striped = stripedCounter()

    val isActive: Boolean = settings.logger !== Logger.None

    val failureCount: Long get() = failures.sum

    fun child(name: String): Logger {
        val created = isolated { settings.logger.child(name) }
        return created.getOrElse {
            failures.add(1L)
            Logger.None
        }
    }

    fun isEnabled(logger: Logger, level: LogLevel): Boolean {
        val enabled = isolated { logger.isEnabled(level) }
        return enabled.getOrElse {
            failures.add(1L)
            false
        }
    }

    fun isSilenced(family: String): Boolean = silenced.any { prefix -> isWithin(family, prefix) }

    inline fun write(logger: Logger, level: LogLevel, crossinline event: LogEventBuilder.() -> String) {
        isolated { logger.log(level, event) }.onFailure { failures.add(1L) }
    }

    inline fun writeAbout(
        family: String,
        logger: Logger,
        level: LogLevel,
        crossinline event: LogEventBuilder.() -> String,
    ) {
        val written = isolated {
            val isWanted = logger.isEnabled(level) && !isSilenced(family)
            if (isWanted) logger.log(level, event)
        }
        written.onFailure { failures.add(1L) }
    }

    private fun isWithin(family: String, prefix: String): Boolean {
        if (!family.startsWith(prefix)) return false
        return family.length == prefix.length || family[prefix.length] == SEPARATOR
    }
}
