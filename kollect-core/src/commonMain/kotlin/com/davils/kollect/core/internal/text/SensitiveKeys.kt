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

package com.davils.kollect.core.internal.text

import com.davils.kore.core.annotation.DavilsInternal

/**
 * The words that make the key of a label or an attribute look sensitive. Internal to the kollect modules: it may change
 * in any release.
 *
 * @since 3.1.0
 */
@DavilsInternal
public object SensitiveKeys {
    private val words: List<String> = listOf(
        "password",
        "secret",
        "token",
        "authorization",
        "cookie",
        "session",
        "api_key",
    )

    /**
     * Tells whether a key contains one of the words.
     *
     * @param key the key.
     * @return whether the key looks sensitive.
     * @since 3.1.0
     */
    public fun matches(key: String): Boolean = words.any(key::contains)
}
