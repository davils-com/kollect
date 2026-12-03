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

package com.davils.kollect.core.internal.registry

import com.davils.kollect.core.Refusal
import com.davils.kollect.core.filter.MeterFilter
import com.davils.kollect.core.meter.Descriptor
import com.davils.kollect.core.meter.Rejection
import com.davils.kollect.core.name.MetricName
import com.davils.kollect.core.snapshot.Unreadable

internal class RegistryListeners(private val listeners: List<RegistryListener>) : RegistryListener {
    override fun declared(descriptor: Descriptor) = listeners.forEach { listener -> listener.declared(descriptor) }

    override fun removed(name: MetricName) = listeners.forEach { listener -> listener.removed(name) }

    override fun refused(name: String, refusal: Refusal) =
        listeners.forEach { listener -> listener.refused(name, refusal) }

    override fun overflowed(name: MetricName) = listeners.forEach { listener -> listener.overflowed(name) }

    override fun unreadable(entry: Unreadable, cause: Throwable?) =
        listeners.forEach { listener -> listener.unreadable(entry, cause) }

    override fun filterFailed(filter: MeterFilter, cause: Throwable) =
        listeners.forEach { listener -> listener.filterFailed(filter, cause) }

    override fun rejected(rejection: Rejection, count: Long) =
        listeners.forEach { listener -> listener.rejected(rejection, count) }

    override fun flush() = listeners.forEach(RegistryListener::flush)

    companion object {
        fun of(listeners: List<RegistryListener>): RegistryListener {
            if (listeners.isEmpty()) return RegistryListener.None
            return listeners.singleOrNull() ?: RegistryListeners(listeners)
        }
    }
}
