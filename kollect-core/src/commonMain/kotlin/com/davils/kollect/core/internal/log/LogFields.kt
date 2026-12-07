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

import com.davils.kollect.core.exposition.RefusedFamily
import com.davils.kollect.core.log.FailureLogging
import com.davils.kollect.core.log.MetricLogging
import com.davils.kollect.core.meter.Descriptor
import com.davils.kore.kheck.record.LogEventBuilder
import com.davils.kore.kheck.record.LogValue
import kotlin.reflect.KClass

private const val ANONYMOUS: String = "<anonymous>"
private const val MAXIMUM_NAMES: Int = 8

internal val KClass<*>.logName: String get() = simpleName ?: ANONYMOUS

internal fun LogEventBuilder.family(name: String) {
    field(name = METRIC_NAME_KEY, value = name)
}

internal fun LogEventBuilder.descriptor(descriptor: Descriptor) {
    family(descriptor.name.value)
    field(name = METRIC_KIND_KEY, value = descriptor.kind.name)
    field(name = METRIC_UNIT_KEY, value = descriptor.unit.ucum)
    val keys = descriptor.labelKeys.map { key -> LogValue.Text(key.value) }
    field(name = LABEL_KEYS_KEY, value = LogValue.Items(keys))
}

internal fun <E : Enum<E>> LogEventBuilder.counts(name: String, counts: Map<E, Long>) {
    group(name) {
        counts.forEach { (key, count) -> field(name = key.name, value = count) }
    }
}

internal fun LogEventBuilder.failure(cause: Throwable, settings: MetricLogging) {
    field(name = FAILURE_TYPE_KEY, value = cause::class.logName)
    if (settings.failures == FailureLogging.Full) cause(cause)
}

internal fun LogEventBuilder.hookFailure(hook: Any, cause: Throwable, settings: MetricLogging) {
    field(name = HOOK_TYPE_KEY, value = hook::class.logName)
    failure(cause, settings)
}

internal fun LogWriter.shownFamilies(refused: List<RefusedFamily>): List<RefusedFamily> =
    refused.filterNot { family -> isSilenced(family.name.value) }

internal fun LogEventBuilder.refusedFamilyFields(refused: List<RefusedFamily>) {
    val problems = refused.groupingBy { family -> family.problem }.eachCount()
    val names = refused.take(MAXIMUM_NAMES).map { family -> LogValue.Text(family.name.value) }
    field(name = COUNT_KEY, value = refused.size)
    counts(PROBLEMS_KEY, problems.mapValues { (_, count) -> count.toLong() })
    field(name = REFUSED_FAMILIES_KEY, value = LogValue.Items(names))
}
