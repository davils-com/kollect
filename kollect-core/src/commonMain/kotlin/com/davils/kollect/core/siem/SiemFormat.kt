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

package com.davils.kollect.core.siem

/**
 * The wire format of SIEM records.
 *
 * @property contentType the content type to send with the encoded bytes.
 * @since 2.1.0
 */
public enum class SiemFormat(public val contentType: String) {
    /**
     * Elastic Common Schema as JSON lines, one object per line.
     *
     * @since 2.1.0
     */
    Ecs("application/x-ndjson"),

    /**
     * Common Event Format, one record per line.
     *
     * @since 2.1.0
     */
    Cef("text/plain; charset=utf-8"),
}
