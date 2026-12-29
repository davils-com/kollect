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

package com.davils.kollect.exposition

/**
 * The text formats a Prometheus server, Grafana Alloy or any other scraper reads.
 *
 * Before 3.0.0 it was part of `kollect-core`, in the package `com.davils.kollect.core.exposition`.
 *
 * @property contentType the media type to answer a scrape with.
 * @since 1.0.0
 */
public enum class ExpositionFormat(public val contentType: String) {
    /**
     * The Prometheus text format, version 0.0.4, which every scraper reads.
     *
     * @since 1.0.0
     */
    PrometheusText("text/plain; version=0.0.4; charset=utf-8"),

    /**
     * OpenMetrics 1.0, with units, `_created` samples, state sets and info families.
     *
     * @since 1.0.0
     */
    OpenMetrics("application/openmetrics-text; version=1.0.0; charset=utf-8"),
}
