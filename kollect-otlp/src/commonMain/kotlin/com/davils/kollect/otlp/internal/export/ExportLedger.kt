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

@file:OptIn(ExperimentalAtomicApi::class)

package com.davils.kollect.otlp.internal.export

import com.davils.kollect.otlp.export.DropReason
import com.davils.kollect.otlp.export.ExportAccounting
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.plusAssign

internal class ExportLedger {
    private val produced: AtomicLong = AtomicLong(0L)
    private val delivered: AtomicLong = AtomicLong(0L)
    private val rejected: AtomicLong = AtomicLong(0L)
    private val dropped: List<AtomicLong> = DropReason.entries.map { AtomicLong(0L) }

    fun produced(points: Long) {
        produced += points
    }

    fun delivered(points: Long, rejectedPoints: Long) {
        val refused = rejectedPoints.coerceIn(minimumValue = 0L, maximumValue = points)
        delivered += points - refused
        rejected += refused
    }

    fun dropped(points: Long, reason: DropReason) {
        dropped[reason.ordinal] += points
    }

    fun accounting(): ExportAccounting {
        val deliveredPoints = delivered.load()
        val rejectedPoints = rejected.load()
        val droppedPoints = DropReason.entries.associateWith { reason -> dropped[reason.ordinal].load() }
        val producedPoints = produced.load()
        return ExportAccounting(
            produced = producedPoints,
            delivered = deliveredPoints,
            rejected = rejectedPoints,
            dropped = droppedPoints.filterValues { points -> points > 0L },
            pending = producedPoints - deliveredPoints - rejectedPoints - droppedPoints.values.sum(),
        )
    }
}
