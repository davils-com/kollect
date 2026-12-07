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

import com.davils.kollect.core.internal.siem.SiemText
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText

private const val MAXIMUM_VENDOR_LENGTH: Int = 63
private const val MAXIMUM_PRODUCT_LENGTH: Int = 63
private const val MAXIMUM_VERSION_LENGTH: Int = 31
private const val HASH_FACTOR: Int = 31

/**
 * The device a SIEM record claims to come from: the vendor, the product and the version of the application that
 * exposes the metrics. The CEF header carries all three; ECS records carry them as `observer.vendor`,
 * `observer.product` and `observer.version`.
 *
 * Vendor and product have 1 to 63 characters, the version 1 to 31. No value holds a control character, a lone
 * surrogate, U+2028 LINE SEPARATOR or U+2029 PARAGRAPH SEPARATOR, so no value can end a line for a reader that splits
 * on them. Pipes and backslashes are allowed: the CEF header escapes them. A device is immutable and safe to share
 * between threads.
 *
 * @property vendor the vendor of the application.
 * @property product the product name of the application.
 * @property version the version of the application.
 * @throws IllegalArgumentException if the vendor or the product is empty or longer than 63 characters, the version is
 *   empty or longer than 31 characters, or any of them holds a control character, a lone surrogate, U+2028 or U+2029.
 * @since 2.1.0
 */
public class Device(public val vendor: String, public val product: String, public val version: String) {
    init {
        requireValid(field = "vendor", value = vendor, maximumLength = MAXIMUM_VENDOR_LENGTH)
        requireValid(field = "product", value = product, maximumLength = MAXIMUM_PRODUCT_LENGTH)
        requireValid(field = "version", value = version, maximumLength = MAXIMUM_VERSION_LENGTH)
    }

    /**
     * Tells whether [other] names the same vendor, product and version.
     *
     * @param other the object to compare with.
     * @return true if [other] is equal.
     * @since 2.1.0
     */
    override fun equals(other: Any?): Boolean {
        if (other !is Device) return false
        return vendor == other.vendor && product == other.product && version == other.version
    }

    /**
     * Returns a hash consistent with [equals].
     *
     * @return the hash.
     * @since 2.1.0
     */
    override fun hashCode(): Int {
        val vendorAndProduct = HASH_FACTOR * vendor.hashCode() + product.hashCode()
        return HASH_FACTOR * vendorAndProduct + version.hashCode()
    }

    /**
     * Shows the device, such as `Device(Acme, billing, 4.2.0)`, with every value written through `SafeText`.
     *
     * @return the device as text.
     * @since 2.1.0
     */
    @OptIn(DavilsInternal::class)
    override fun toString(): String =
        "Device(${SafeText.text(vendor)}, ${SafeText.text(product)}, ${SafeText.text(version)})"

    private fun requireValid(field: String, value: String, maximumLength: Int) {
        val isValid = value.length in 1..maximumLength && SiemText.isWritable(value)
        require(isValid) {
            "device $field ${quoted(value)} is no text of 1 to $maximumLength characters " +
                "without control characters or line separators"
        }
    }

    @OptIn(DavilsInternal::class)
    private fun quoted(value: String): String = SafeText.quoted(value)
}
