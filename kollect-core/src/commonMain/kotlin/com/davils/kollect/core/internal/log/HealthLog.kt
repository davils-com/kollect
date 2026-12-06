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

package com.davils.kollect.core.internal.log

import com.davils.kollect.core.health.HealthReport
import com.davils.kollect.core.health.HealthStatus
import com.davils.kollect.core.health.MemberReport
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.collection.OrderedMap
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger
import com.davils.kore.kheck.record.LogValue
import kotlin.time.Duration

private const val BUILT: String = "A health registry was built"
private const val EVALUATED: String = "A health registry evaluated its members"
private const val CHANGED: String = "A status of health changed"
private const val NOT_UP: String = "A member of the health registry is not up"
private const val INDICATOR_FAILED: String = "A health indicator failed"
private const val INDICATOR_TIMED_OUT: String = "A health indicator did not answer in time"

internal class HealthLog(val writer: LogWriter) {
    private val health: Logger = writer.child("health")
    private var previous: OrderedMap<String, HealthStatus> = OrderedMap()
    private var overall: HealthStatus? = null

    fun built(members: Int) {
        writer.write(health, LogLevel.Debug) {
            field(name = MEMBERS_KEY, value = members)
            BUILT
        }
    }

    fun evaluated(report: HealthReport) {
        if (!writer.isActive) return
        writer.write(health, LogLevel.Debug) {
            field(name = STATUS_KEY, value = report.status.name)
            field(name = MEMBERS_KEY, value = report.members.size)
            EVALUATED
        }
        val next = OrderedMap<String, HealthStatus>()
        report.members.forEach { member ->
            next[member.path] = member.status
            previous[member.path]?.let { from -> changed(path = member.path, from = from, to = member.status) }
            if (member.status != HealthStatus.Up) notUp(member)
        }
        overall?.let { from -> changed(path = null, from = from, to = report.status) }
        previous = next
        overall = report.status
    }

    fun indicatorFailed(path: String, indicator: Any, cause: Throwable) {
        writer.write(health, LogLevel.Warn) {
            field(name = MEMBER_KEY, value = path)
            hookFailure(indicator, cause, writer.settings)
            INDICATOR_FAILED
        }
    }

    fun indicatorTimedOut(path: String, timeout: Duration) {
        writer.write(health, LogLevel.Warn) {
            field(name = MEMBER_KEY, value = path)
            duration(name = TIMEOUT_KEY, value = timeout)
            INDICATOR_TIMED_OUT
        }
    }

    private fun changed(path: String?, from: HealthStatus, to: HealthStatus) {
        if (from == to) return
        writer.write(health, levelOf(to)) {
            path?.let { member -> field(name = MEMBER_KEY, value = member) }
            field(name = PREVIOUS_STATUS_KEY, value = from.name)
            field(name = STATUS_KEY, value = to.name)
            CHANGED
        }
    }

    private fun notUp(member: MemberReport) {
        writer.write(health, LogLevel.Debug) {
            field(name = MEMBER_KEY, value = member.path)
            field(name = STATUS_KEY, value = member.status.name)
            field(
                name = REASONS_KEY,
                value = LogValue.Items(member.reasons.map { reason -> LogValue.Text(reason.name) }),
            )
            NOT_UP
        }
    }

    private fun levelOf(status: HealthStatus): LogLevel = when (status) {
        HealthStatus.Up -> LogLevel.Info
        HealthStatus.Degraded -> LogLevel.Warn
        HealthStatus.Down -> LogLevel.Error
    }
}
