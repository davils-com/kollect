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

import com.davils.kollect.core.internal.siem.LINE_SEPARATOR
import com.davils.kollect.core.internal.siem.PARAGRAPH_SEPARATOR
import com.davils.kore.core.annotation.DavilsInternal
import com.davils.kore.core.text.SafeText
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

private const val VENDOR_LIMIT: Int = 63
private const val VERSION_LIMIT: Int = 31

private fun deviceOf(vendor: String = "v", product: String = "p", version: String = "1"): Device =
    Device(vendor = vendor, product = product, version = version)

@OptIn(DavilsInternal::class)
class DeviceTest : FunSpec({
    test("accepts names at their limits") {
        val device = deviceOf(
            vendor = "a".repeat(VENDOR_LIMIT),
            product = "b".repeat(VENDOR_LIMIT),
            version = "1".repeat(VERSION_LIMIT),
        )
        device.vendor shouldBe "a".repeat(VENDOR_LIMIT)
    }

    test("refuses names past their limits") {
        shouldThrow<IllegalArgumentException> { deviceOf(vendor = "a".repeat(VENDOR_LIMIT + 1)) }
        shouldThrow<IllegalArgumentException> { deviceOf(product = "b".repeat(VENDOR_LIMIT + 1)) }
        shouldThrow<IllegalArgumentException> { deviceOf(version = "1".repeat(VERSION_LIMIT + 1)) }
        shouldThrow<IllegalArgumentException> { deviceOf(vendor = "") }
        shouldThrow<IllegalArgumentException> { deviceOf(product = "") }
        shouldThrow<IllegalArgumentException> { deviceOf(version = "") }
    }

    test("refuses control characters and lone surrogates") {
        listOf("Ac\nme", "Ac\u0000me", "\uD800").forEach { hostile ->
            val failure = shouldThrow<IllegalArgumentException> { deviceOf(vendor = hostile) }
            failure.message.orEmpty() shouldContain SafeText.quoted(hostile)
            failure.message.orEmpty() shouldNotContain "\n"
        }
    }

    test("refuses line and paragraph separators in every value") {
        listOf(LINE_SEPARATOR, PARAGRAPH_SEPARATOR).forEach { separator ->
            val hostile = "Ac${separator}me"
            shouldThrow<IllegalArgumentException> { deviceOf(vendor = hostile) }
            shouldThrow<IllegalArgumentException> { deviceOf(product = hostile) }
            val failure = shouldThrow<IllegalArgumentException> { deviceOf(version = hostile) }
            failure.message.orEmpty() shouldNotContain separator.toString()
        }
    }

    test("accepts pipes and backslashes, which the header escapes") {
        deviceOf(vendor = "A|c\\me").vendor shouldBe "A|c\\me"
    }

    test("compares and shows by value") {
        val device = deviceOf(vendor = "Acme", product = "billing", version = "4.2.0")
        val same = deviceOf(vendor = "Acme", product = "billing", version = "4.2.0")
        device shouldBe same
        device.hashCode() shouldBe same.hashCode()
        device.toString() shouldBe "Device(Acme, billing, 4.2.0)"
    }

    test("names its content types") {
        SiemFormat.Ecs.contentType shouldBe "application/x-ndjson"
        SiemFormat.Cef.contentType shouldBe "text/plain; charset=utf-8"
    }
})
