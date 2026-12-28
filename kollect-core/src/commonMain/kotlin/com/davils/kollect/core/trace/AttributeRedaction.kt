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

package com.davils.kollect.core.trace

import com.davils.kollect.core.internal.text.SensitiveKeys
import com.davils.kollect.core.name.LabelKey
import com.davils.kore.core.annotation.DavilsInternal

/**
 * Decides which attribute values a [SpanRecorder] replaces with the redaction marker of Kore, `****`, before it stores
 * them, so a secret that reached a span is neither kept nor exported.
 *
 * A redaction is called on the thread that adds the attribute and must return quickly. One that throws redacts the
 * value and is counted in [SpanRecorder.failures].
 *
 * @since 3.1.0
 */
public fun interface AttributeRedaction {
    /**
     * Tells whether the values of the attribute [key] are redacted.
     *
     * @param key the key.
     * @return true to record the redaction marker instead of the value.
     * @since 3.1.0
     */
    public fun redacts(key: LabelKey): Boolean

    /**
     * The redactions kollect offers.
     *
     * @since 3.1.0
     */
    public companion object {
        /**
         * Redacts every attribute whose key contains `password`, `secret`, `token`, `authorization`, `cookie`,
         * `session` or `api_key`, the words the expositions redact labels by.
         *
         * @since 3.1.0
         */
        public val Sensitive: AttributeRedaction = AttributeRedaction { key -> SensitiveKeys.matches(key.value) }

        /**
         * Redacts nothing.
         *
         * @since 3.1.0
         */
        public val None: AttributeRedaction = AttributeRedaction { false }
    }
}
