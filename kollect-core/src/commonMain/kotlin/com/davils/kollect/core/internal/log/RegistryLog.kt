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

import com.davils.kollect.core.Refusal
import com.davils.kollect.core.filter.MeterFilter
import com.davils.kollect.core.internal.registry.RegistryListener
import com.davils.kollect.core.limit.RegistryLimits
import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.meter.Rejection
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.snapshot.MetricsSnapshot
import com.davils.kollect.core.snapshot.Unreadable
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.concurrency.Guard
import com.davils.kore.core.concurrency.guard
import com.davils.kore.kheck.LogLevel
import com.davils.kore.kheck.Logger

internal const val MAXIMUM_PENDING: Int = 1_024

private const val CREATED: String = "A registry was created"
private const val CLOSED: String = "The registry closed"
private const val DECLARED: String = "A family was declared"
private const val REMOVED: String = "A family was removed"
private const val REFUSED: String = "A declaration of a family was refused"
private const val OVERFLOWED: String = "A family reached its limit of series and records new series in its overflow"
private const val UNREADABLE: String = "A family could not be read for a snapshot"
private const val FILTER_FAILED: String = "A filter of the registry failed"
private const val REJECTED: String = "The registry rejected measurements"
private const val EVENTS_REJECTED: String = "The registry could not publish events"
private const val RECORDS_LOST: String = "The registry left out log records it could not keep"
private const val SNAPSHOT: String = "The registry took a snapshot"

internal class RegistryLog(val writer: LogWriter) : RegistryListener {
    private val registry: Logger = writer.child("registry")
    private val guard: Guard = guard()
    private val pending: MutableList<RegistryRecord> = mutableListOf()
    private val rejected: LongArray = LongArray(Rejection.entries.size)
    private var lost: Long = 0L
    private var reportedEvents: Long = 0L

    override fun declared(descriptor: Descriptor) = add(RegistryRecord.Declared(descriptor))

    override fun removed(name: MetricName) = add(RegistryRecord.Removed(name))

    override fun refused(name: String, refusal: Refusal) = add(RegistryRecord.Refused(name, refusal))

    override fun overflowed(name: MetricName) = add(RegistryRecord.Overflowed(name))

    override fun unreadable(entry: Unreadable, cause: Throwable?) = add(RegistryRecord.Unread(entry, cause))

    override fun filterFailed(filter: MeterFilter, cause: Throwable) = add(RegistryRecord.FilterFailed(filter, cause))

    override fun rejected(rejection: Rejection, count: Long) {
        guard.locked { rejected[rejection.ordinal] += count }
    }

    override fun flush() {
        val records = guard.locked { pending.toList().also { pending.clear() } }
        records.forEach(::write)
        val counts = guard.locked { takenRejections() }
        if (counts.isNotEmpty()) rejectedMeasurements(counts)
        val lostRecords = guard.locked { lost.also { lost = 0L } }
        if (lostRecords > 0L) recordsLost(lostRecords)
    }

    fun created(limits: RegistryLimits) {
        writer.write(registry, LogLevel.Debug) {
            field(name = FAMILY_LIMIT_KEY, value = limits.maximumFamilies)
            field(name = SERIES_LIMIT_KEY, value = limits.maximumSeries)
            CREATED
        }
    }

    fun closed() {
        writer.write(registry, LogLevel.Info) { CLOSED }
    }

    fun snapshot(snapshot: MetricsSnapshot, series: Int) {
        writer.write(registry, LogLevel.Trace) {
            field(name = FAMILIES_KEY, value = snapshot.families.size)
            field(name = SERIES_KEY, value = series)
            field(name = UNREADABLE_KEY, value = snapshot.unreadable.size)
            SNAPSHOT
        }
    }

    fun eventsRejected(total: Long) {
        val delta = guard.locked { (total - reportedEvents).also { grown -> if (grown > 0L) reportedEvents = total } }
        if (delta <= 0L) return
        writer.write(registry, LogLevel.Warn) {
            field(name = COUNT_KEY, value = delta)
            EVENTS_REJECTED
        }
    }

    private fun add(record: RegistryRecord) {
        guard.locked {
            val isRoomy = pending.size < MAXIMUM_PENDING
            if (isRoomy) pending.add(record)
            if (!isRoomy) lost += 1L
        }
    }

    private fun takenRejections(): Map<Rejection, Long> {
        val taken = Rejection.entries.filter { rejection -> rejected[rejection.ordinal] > 0L }
        val counts = taken.associateWith { rejection -> rejected[rejection.ordinal] }
        rejected.fill(0L)
        return counts
    }

    private fun write(record: RegistryRecord) = when (record) {
        is RegistryRecord.Declared -> declaredFamily(record.descriptor)
        is RegistryRecord.Removed -> removedFamily(record.name)
        is RegistryRecord.Refused -> refusedFamily(record.name, record.refusal)
        is RegistryRecord.Overflowed -> overflowedFamily(record.name)
        is RegistryRecord.Unread -> unreadableFamily(record.entry, record.cause)
        is RegistryRecord.FilterFailed -> failedFilter(record.filter, record.cause)
    }

    private fun declaredFamily(descriptor: Descriptor) {
        writer.writeAbout(descriptor.name.value, registry, LogLevel.Debug) {
            descriptor(descriptor)
            DECLARED
        }
    }

    private fun removedFamily(name: MetricName) {
        writer.writeAbout(name.value, registry, LogLevel.Debug) {
            family(name.value)
            REMOVED
        }
    }

    private fun refusedFamily(name: String, refusal: Refusal) {
        val level = LogLevel.Info.takeIf { refusal is Refusal.Closed } ?: LogLevel.Warn
        writer.writeAbout(name, registry, level) {
            family(name)
            field(name = REFUSAL_KEY, value = refusal.label)
            (refusal as? Refusal.LimitReached)?.let { reached -> field(name = LIMIT_KEY, value = reached.limit) }
            (refusal as? Refusal.Invalid)?.let { invalid -> field(name = PROBLEM_KEY, value = invalid.problem) }
            (refusal as? Refusal.Conflict)?.let { conflict ->
                field(
                    name = REASON_KEY,
                    value = conflict.existing.kind.name,
                )
            }
            REFUSED
        }
    }

    private fun overflowedFamily(name: MetricName) {
        writer.writeAbout(name.value, registry, LogLevel.Warn) {
            family(name.value)
            OVERFLOWED
        }
    }

    private fun unreadableFamily(entry: Unreadable, cause: Throwable?) {
        writer.writeAbout(entry.name.value, registry, LogLevel.Warn) {
            family(entry.name.value)
            field(name = REASON_KEY, value = entry.reason.name)
            cause?.let { failure -> failure(failure, writer.settings) }
            UNREADABLE
        }
    }

    private fun failedFilter(filter: MeterFilter, cause: Throwable) {
        writer.write(registry, LogLevel.Warn) {
            hookFailure(filter, cause, writer.settings)
            FILTER_FAILED
        }
    }

    private fun rejectedMeasurements(counts: Map<Rejection, Long>) {
        writer.write(registry, LogLevel.Warn) {
            counts(REJECTIONS_KEY, counts)
            REJECTED
        }
    }

    private fun recordsLost(count: Long) {
        writer.write(registry, LogLevel.Warn) {
            field(name = COUNT_KEY, value = count)
            RECORDS_LOST
        }
    }
}
