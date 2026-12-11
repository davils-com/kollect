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

import com.davils.kollect.core.log.FailureLogging
import com.davils.kollect.core.log.MetricLogging
import com.davils.kollect.core.meter.Descriptor
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.kheck.record.LogEventBuilder
import com.davils.kore.kheck.record.LogValue
import kotlin.reflect.KClass

private const val ANONYMOUS: String = "<anonymous>"

/**
 * The simple name of a class as a log field shows it, or `<anonymous>`. Internal to the kollect modules: it may change
 * in any release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public val KClass<*>.logName: String get() = simpleName ?: ANONYMOUS

/**
 * Writes the name of a family as the field `kollect.metric.name`. Internal to the kollect modules: it may change in any
 * release.
 *
 * @param name the name of the family.
 * @since 3.0.0
 */
@DavilsInternal
public fun LogEventBuilder.family(name: String) {
    field(name = METRIC_NAME_KEY, value = name)
}

internal fun LogEventBuilder.descriptor(descriptor: Descriptor) {
    family(descriptor.name.value)
    field(name = METRIC_KIND_KEY, value = descriptor.kind.name)
    field(name = METRIC_UNIT_KEY, value = descriptor.unit.ucum)
    val keys = descriptor.labelKeys.map { key -> LogValue.Text(key.value) }
    field(name = LABEL_KEYS_KEY, value = LogValue.Items(keys))
}

/**
 * Writes a group of counts keyed by the names of the constants of an enum. Internal to the kollect modules: it may
 * change in any release.
 *
 * @param E the enum whose constants key the counts.
 * @param name the name of the group.
 * @param counts the count of each constant.
 * @since 3.0.0
 */
@DavilsInternal
public fun <E : Enum<E>> LogEventBuilder.counts(name: String, counts: Map<E, Long>) {
    group(name) {
        counts.forEach { (key, count) -> field(name = key.name, value = count) }
    }
}

/**
 * Writes the type of a failure and, when the settings log failures in full, its message and stack. Internal to the
 * kollect modules: it may change in any release.
 *
 * @param cause the failure.
 * @param settings the logging settings of the component.
 * @since 3.0.0
 */
@DavilsInternal
public fun LogEventBuilder.failure(cause: Throwable, settings: MetricLogging) {
    field(name = FAILURE_TYPE_KEY, value = cause::class.logName)
    if (settings.failures == FailureLogging.Full) cause(cause)
}

/**
 * Writes the type of a failing hook, such as a transport or an observer, and its failure. Internal to the kollect
 * modules: it may change in any release.
 *
 * @param hook the hook that failed.
 * @param cause the failure.
 * @param settings the logging settings of the component.
 * @since 3.0.0
 */
@DavilsInternal
public fun LogEventBuilder.hookFailure(hook: Any, cause: Throwable, settings: MetricLogging) {
    field(name = HOOK_TYPE_KEY, value = hook::class.logName)
    failure(cause, settings)
}
