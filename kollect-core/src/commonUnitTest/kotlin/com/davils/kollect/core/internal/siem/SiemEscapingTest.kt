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

package com.davils.kollect.core.internal.siem

import com.davils.kollect.core.name.LabelKey
import com.davils.kore.testing.HostileFragments
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val QUOTE: Char = '"'
private const val ESCAPE: Char = '\\'

private fun backslashesBefore(text: String, index: Int): Int =
    text.substring(startIndex = 0, endIndex = index).takeLastWhile { character -> character == ESCAPE }.length

class SiemEscapingTest : FunSpec({
    test("escapes JSON strings by RFC 8259") {
        SiemEscaping.jsonString("""a"b\c""") shouldBe """"a\"b\\c""""
        SiemEscaping.jsonString("\b\u000C\n\r\t") shouldBe """"\b\f\n\r\t""""
        SiemEscaping.jsonString("\u0001") shouldBe """"\u0001""""
        SiemEscaping.jsonString("\u007F") shouldBe """"\u007f""""
    }

    test("keeps JSON strings on one line") {
        SiemEscaping.jsonString("a\u2028b\u2029c") shouldBe "${QUOTE}a${ESCAPE}u2028b${ESCAPE}u2029c$QUOTE"
        SiemEscaping.jsonString("\uD800") shouldBe """"\ud800""""
        SiemEscaping.jsonString("\uDC00x") shouldBe """"\udc00x""""
        SiemEscaping.jsonString("\uD800\uD800") shouldBe """"\ud800\ud800""""
        SiemEscaping.jsonString("é中😀") shouldBe """"é中😀""""
    }

    test("handles empty text and lone surrogates") {
        SiemEscaping.jsonString("") shouldBe "${QUOTE}$QUOTE"
        SiemEscaping.cefHeader("") shouldBe ""
        SiemEscaping.cefValue("") shouldBe ""
        SiemEscaping.jsonString("\uD800😀") shouldBe "${QUOTE}${ESCAPE}ud800😀$QUOTE"
        SiemEscaping.cefValue("a\uD800b") shouldBe "a\uD800b"
    }

    test("escapes the CEF header") {
        SiemEscaping.cefHeader("""a|b\c""") shouldBe """a\|b\\c"""
    }

    test("escapes CEF extension values") {
        SiemEscaping.cefValue("a=b\\c\nd\re|f") shouldBe """a\=b\\c\nd\re|f"""
    }

    test("never leaves a line break or a raw delimiter") {
        HostileFragments.all.forEach { fragment ->
            val json = SiemEscaping.jsonString(fragment)
            val value = SiemEscaping.cefValue(fragment)
            json.contains('\n') shouldBe false
            json.contains('\r') shouldBe false
            value.contains('\n') shouldBe false
            value.contains('\r') shouldBe false
            value.indices.filter { index -> value[index] == '=' }.forEach { index ->
                backslashesBefore(value, index) % 2 shouldBe 1
            }
        }
    }

    test("translates label keys for ECS") {
        SiemEscaping.ecsLabelKey(LabelKey.of("http.request.method")) shouldBe "http_request_method"
    }
})
