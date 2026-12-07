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

internal const val FAILURE_TYPE_KEY: String = "error.type"
internal const val STATUS_CODE_KEY: String = "http.response.status_code"

internal const val METRIC_NAME_KEY: String = "kollect.metric.name"
internal const val METRIC_KIND_KEY: String = "kollect.metric.kind"
internal const val METRIC_UNIT_KEY: String = "kollect.metric.unit"
internal const val LABEL_KEYS_KEY: String = "kollect.label.keys"
internal const val REFUSAL_KEY: String = "kollect.refusal"
internal const val PROBLEM_KEY: String = "kollect.problem"
internal const val LIMIT_KEY: String = "kollect.limit"
internal const val REASON_KEY: String = "kollect.reason"
internal const val REJECTIONS_KEY: String = "kollect.rejections"
internal const val COUNT_KEY: String = "kollect.count"
internal const val FAMILIES_KEY: String = "kollect.families"
internal const val SERIES_KEY: String = "kollect.series"
internal const val UNREADABLE_KEY: String = "kollect.unreadable"
internal const val HOOK_TYPE_KEY: String = "kollect.hook.type"
internal const val FAMILY_LIMIT_KEY: String = "kollect.limit.families"
internal const val SERIES_LIMIT_KEY: String = "kollect.limit.series"

internal const val INTERVAL_KEY: String = "kollect.export.interval"
internal const val TEMPORALITY_KEY: String = "kollect.export.temporality"
internal const val POINTS_KEY: String = "kollect.export.points"
internal const val REQUESTS_KEY: String = "kollect.export.requests"
internal const val REJECTED_POINTS_KEY: String = "kollect.export.rejected_points"
internal const val ATTEMPT_KEY: String = "kollect.export.attempt"
internal const val DELAY_KEY: String = "kollect.export.delay"
internal const val DROP_REASON_KEY: String = "kollect.export.drop_reason"
internal const val PENDING_KEY: String = "kollect.export.pending"
internal const val TIMEOUT_KEY: String = "kollect.export.timeout"

internal const val VERDICT_KEY: String = "kollect.ingest.verdict"
internal const val SOURCE_KEY: String = "kollect.ingest.source"
internal const val ACCEPTED_KEY: String = "kollect.ingest.accepted"
internal const val BYTES_KEY: String = "kollect.bytes"
internal const val SOURCES_KEY: String = "kollect.ingest.sources"
internal const val RULES_KEY: String = "kollect.ingest.rules"

internal const val STATUS_KEY: String = "kollect.health.status"
internal const val PREVIOUS_STATUS_KEY: String = "kollect.health.previous_status"
internal const val MEMBER_KEY: String = "kollect.health.member"
internal const val MEMBERS_KEY: String = "kollect.health.members"
internal const val REASONS_KEY: String = "kollect.health.reasons"

internal const val FORMAT_KEY: String = "kollect.exposition.format"
internal const val PROBLEMS_KEY: String = "kollect.exposition.problems"
internal const val REFUSED_FAMILIES_KEY: String = "kollect.exposition.refused_families"

internal const val SIEM_FORMAT_KEY: String = "kollect.siem.format"
internal const val RECORDS_KEY: String = "kollect.siem.records"

internal const val BINDER_KEY: String = "kollect.binder"
internal const val DISPATCHER_KEY: String = "kollect.binder.dispatcher"
internal const val MONITOR_KEY: String = "kollect.binder.monitor"
internal const val OUTCOME_KEY: String = "kollect.binder.outcome"
