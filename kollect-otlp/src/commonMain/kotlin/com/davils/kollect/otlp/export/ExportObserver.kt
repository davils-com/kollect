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

package com.davils.kollect.otlp.export

/**
 * Receives what an exporter does, for an application to map to its own metrics or alerts. The exporter logs the same
 * events itself, to the child `export` of the logger it was given.
 *
 * The observer is called on the coroutine of the exporter and must return quickly. An observer that throws never
 * disturbs the export; its failure is logged as a warning.
 *
 * Before 3.0.0 it was part of `kollect-core`, in the package `com.davils.kollect.core.export`.
 *
 * @since 1.0.0
 */
public fun interface ExportObserver {
    /**
     * Receives [event].
     *
     * @param event what happened.
     * @since 1.0.0
     */
    public fun observe(event: ExportEvent)

    /**
     * The observer that receives nothing.
     *
     * @since 1.0.0
     */
    public companion object {
        /**
         * Receives nothing.
         *
         * @since 1.0.0
         */
        public val None: ExportObserver = ExportObserver { }
    }
}
