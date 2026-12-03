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

package com.davils.kollect.core

import com.davils.kollect.core.filter.MeterFilter
import com.davils.kollect.core.internal.event.RegistryEvents
import com.davils.kollect.core.limit.RegistryLimits
import com.davils.kollect.core.log.MetricLogging
import com.davils.konfetti.core.EventBus
import com.davils.kore.core.annotation.DavilsDsl

/**
 * Configures a [MeterRegistry] while [meterRegistry] builds it: its limits, its filters, its events and its logging.
 *
 * @since 1.0.0
 */
@DavilsDsl
public class MeterRegistryBuilder internal constructor() {
    /**
     * The limits of the registry; [RegistryLimits.Default] by default.
     *
     * @since 1.0.0
     */
    public var limits: RegistryLimits = RegistryLimits.Default

    internal val filters: MutableList<MeterFilter> = mutableListOf()

    internal var events: RegistryEvents? = null

    /**
     * Where the registry and the binders bound to it log, built with [com.davils.kollect.core.log.metricLogging]:
     * [MetricLogging.None] by default, which writes nothing.
     *
     * The registry writes to the child `registry` of the logger: its creation and its close, the families it declares
     * and removes, refused declarations, families that overflow or cannot be read, failing filters and, once per
     * snapshot, the measurements it rejected. It writes these records after it releases its locks, at the latest with
     * the next declaration or snapshot. The binders write to the child `binders`. A registry with a logger also counts
     * the calls of the logger that threw in the family `kollect.logging.failures`.
     *
     * @since 1.2.0
     */
    public var logging: MetricLogging = MetricLogging.None

    /**
     * Publishes the events of the registry on the topic [com.davils.kollect.core.event.MetricTopics.REGISTRY] of
     * [bus], declaring the topic if the bus has none.
     *
     * The registry collects events while it works and publishes them after each declaration and snapshot with
     * `offer`, so it never waits for the bus; an event the bus rejects, or one beyond 1,024 waiting events, is dropped
     * and counted in the family `kollect.events.rejected`.
     *
     * @param bus the bus.
     * @throws com.davils.konfetti.core.error.TopicTypeMismatchException if the bus has the topic for another event
     *   type.
     * @since 1.0.0
     */
    public fun events(bus: EventBus) {
        events = RegistryEvents(bus)
    }

    /**
     * Adds [filter] after the filters added before.
     *
     * @param filter the filter.
     * @throws IllegalArgumentException if the registry would have more than [RegistryLimits.maximumFilters] filters.
     * @since 1.0.0
     */
    public fun filter(filter: MeterFilter) {
        require(filters.size < limits.maximumFilters) { "A registry has at most ${limits.maximumFilters} filters" }
        filters.add(filter)
    }
}
