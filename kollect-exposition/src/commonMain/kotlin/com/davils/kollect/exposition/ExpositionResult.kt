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

import com.davils.kollect.core.Payload
import com.davils.kore.core.annotation.DavilsInternal

/**
 * The result of writing an exposition: the bytes to answer a scrape with, or a refusal of the whole exposition.
 *
 * Before 3.0.0 it was part of `kollect-core`, in the package `com.davils.kollect.core.exposition`.
 *
 * @since 1.0.0
 */
public sealed interface ExpositionResult {
    /**
     * The exposition was written.
     *
     * @property payload the bytes and their content type.
     * @property report what was written and which families were left out.
     * @since 1.0.0
     */
    public class Written @DavilsInternal public constructor(
        public val payload: Payload,
        public val report: ExpositionReport
    ) :
        ExpositionResult {
        /**
         * Shows the result, such as `Written(Payload(…), ExpositionReport(…))`.
         *
         * @return the result as text.
         * @since 1.0.0
         */
        override fun toString(): String = "Written($payload, $report)"
    }

    /**
     * The exposition would exceed its limits and was not written; an application answers the scrape with an error,
     * never with part of an exposition.
     *
     * @property limit the name of the limit, such as `maximumBytes`.
     * @since 1.0.0
     */
    public class Refused @DavilsInternal public constructor(public val limit: String) : ExpositionResult {
        /**
         * Shows the result, such as `Refused(maximumBytes)`.
         *
         * @return the result as text.
         * @since 1.0.0
         */
        override fun toString(): String = "Refused($limit)"
    }
}
