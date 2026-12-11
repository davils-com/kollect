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

import com.davils.kore.core.annotation.DavilsInternal

internal const val FAILURE_TYPE_KEY: String = "error.type"

/**
 * The field key `kollect.metric.name` of the log records of kollect. Internal to the kollect modules: it may change in
 * any release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val METRIC_NAME_KEY: String = "kollect.metric.name"

internal const val METRIC_KIND_KEY: String = "kollect.metric.kind"
internal const val METRIC_UNIT_KEY: String = "kollect.metric.unit"
internal const val LABEL_KEYS_KEY: String = "kollect.label.keys"
internal const val REFUSAL_KEY: String = "kollect.refusal"
internal const val PROBLEM_KEY: String = "kollect.problem"

/**
 * The field key `kollect.limit` of the log records of kollect. Internal to the kollect modules: it may change in any
 * release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val LIMIT_KEY: String = "kollect.limit"

/**
 * The field key `kollect.reason` of the log records of kollect. Internal to the kollect modules: it may change in any
 * release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val REASON_KEY: String = "kollect.reason"

/**
 * The field key `kollect.rejections` of the log records of kollect. Internal to the kollect modules: it may change in
 * any release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val REJECTIONS_KEY: String = "kollect.rejections"

/**
 * The field key `kollect.count` of the log records of kollect. Internal to the kollect modules: it may change in any
 * release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val COUNT_KEY: String = "kollect.count"

/**
 * The field key `kollect.families` of the log records of kollect. Internal to the kollect modules: it may change in any
 * release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val FAMILIES_KEY: String = "kollect.families"

/**
 * The field key `kollect.series` of the log records of kollect. Internal to the kollect modules: it may change in any
 * release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val SERIES_KEY: String = "kollect.series"

internal const val UNREADABLE_KEY: String = "kollect.unreadable"

/**
 * The field key `kollect.hook.type` of the log records of kollect. Internal to the kollect modules: it may change in
 * any release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val HOOK_TYPE_KEY: String = "kollect.hook.type"

internal const val FAMILY_LIMIT_KEY: String = "kollect.limit.families"
internal const val SERIES_LIMIT_KEY: String = "kollect.limit.series"

/**
 * The field key `kollect.export.timeout` of the log records of kollect. Internal to the kollect modules: it may change
 * in any release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val TIMEOUT_KEY: String = "kollect.export.timeout"

/**
 * The field key `kollect.bytes` of the log records of kollect. Internal to the kollect modules: it may change in any
 * release.
 *
 * @since 3.0.0
 */
@DavilsInternal
public const val BYTES_KEY: String = "kollect.bytes"

internal const val STATUS_KEY: String = "kollect.health.status"
internal const val PREVIOUS_STATUS_KEY: String = "kollect.health.previous_status"
internal const val MEMBER_KEY: String = "kollect.health.member"
internal const val MEMBERS_KEY: String = "kollect.health.members"
internal const val REASONS_KEY: String = "kollect.health.reasons"

internal const val BINDER_KEY: String = "kollect.binder"
internal const val DISPATCHER_KEY: String = "kollect.binder.dispatcher"
internal const val MONITOR_KEY: String = "kollect.binder.monitor"
internal const val OUTCOME_KEY: String = "kollect.binder.outcome"
