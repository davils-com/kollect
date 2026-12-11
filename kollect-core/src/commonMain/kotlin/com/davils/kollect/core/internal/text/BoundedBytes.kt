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
 * Collects the UTF-8 bytes of texts up to a maximum and refuses the text that would exceed it. Internal to the kollect
 * modules: it may change in any release.
 *
 * A collector is not safe for concurrent use.
 *
 * @param maximum the most bytes it holds.
 * @since 3.0.0
 */
@DavilsInternal
public class BoundedBytes(private val maximum: Int) {
    private val chunks: MutableList<ByteArray> = mutableListOf()
    private var size: Int = 0

    /**
     * Appends the UTF-8 bytes of [text] if they fit.
     *
     * @param text the text.
     * @return whether the text fit; a text that does not fit leaves the bytes unchanged.
     * @since 3.0.0
     */
    public fun append(text: String): Boolean {
        val bytes = text.encodeToByteArray()
        if (bytes.size > maximum - size) return false
        chunks.add(bytes)
        size += bytes.size
        return true
    }

    /**
     * Returns the bytes collected so far.
     *
     * @return a fresh array of the bytes.
     * @since 3.0.0
     */
    public fun toByteArray(): ByteArray {
        val result = ByteArray(size)
        var offset = 0
        chunks.forEach { chunk ->
            chunk.copyInto(result, offset)
            offset += chunk.size
        }
        return result
    }
}
