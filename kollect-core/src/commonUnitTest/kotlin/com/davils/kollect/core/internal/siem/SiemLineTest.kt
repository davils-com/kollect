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
import com.davils.kollect.core.siem.Device
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.time.Instant

private val DEVICE: Device = Device(vendor = "Acme", product = "billing", version = "4.2.0")
private val AT: Instant = Instant.fromEpochMilliseconds(1_700_000_000_500L)
private const val LINE_END: String = "\n"
private const val METRIC: String = "metric"
private const val FAMILY: String = "http.requests"
private const val ECS_START: String = """{"@timestamp":"2023-11-14T22:13:20.500Z","ecs":{"version":"$ECS_VERSION"},"""
private const val OBSERVER: String = """"observer":{"vendor":"Acme","product":"billing","version":"4.2.0"}"""

private fun metricRecord(fields: List<SiemField>): SiemRecord = SiemRecord(
    at = AT,
    kind = RecordKind.Metric,
    dataset = "kollect.metrics",
    action = METRIC,
    title = "Metric point",
    severity = 0,
    outcome = null,
    labels = listOf(LabelKey.of("method") to "GET", LabelKey.of("http.route") to "/a"),
    fields = fields,
)

private val METRIC_FIELDS: List<SiemField> = listOf(
    SiemField.Group(
        name = METRIC,
        fields = listOf(
            SiemField.Text(name = "name", value = FAMILY),
            SiemField.Text(name = "kind", value = "Counter"),
            SiemField.Decimal(name = "value", value = 12.0),
            SiemField.DecimalList(name = "bounds", values = listOf(1.0, 2.5)),
            SiemField.WholeList(name = "bucket_counts", values = listOf(1L, 2L, 3L)),
        ),
    ),
)

private val EVENT_RECORD: SiemRecord = SiemRecord(
    at = AT,
    kind = RecordKind.Event,
    dataset = "kollect.registry",
    action = "family-overflowed",
    title = "Family overflowed",
    severity = 6,
    outcome = "failure",
    labels = emptyList(),
    fields = listOf(
        SiemField.Group(name = METRIC, fields = listOf(SiemField.Text(name = "name", value = FAMILY))),
    ),
)

class SiemLineTest : FunSpec({
    test("renders a metric record as one ECS line") {
        val expected = listOf(
            ECS_START,
            """"event":{"kind":"metric","dataset":"kollect.metrics"},""",
            "$OBSERVER,",
            """"labels":{"method":"GET","http_route":"/a"},""",
            """"kollect":{"metric":{"name":"http.requests","kind":"Counter","value":12,""",
            """"bounds":[1,2.5],"bucket_counts":[1,2,3]}}}""",
            LINE_END,
        ).joinToString(separator = "")
        EcsLine.of(record = metricRecord(METRIC_FIELDS), device = DEVICE) shouldBe expected
    }

    test("renders an event record as ECS without empty labels") {
        val expected = listOf(
            ECS_START,
            """"event":{"kind":"event","dataset":"kollect.registry","action":"family-overflowed",""",
            """"severity":6,"outcome":"failure"},""",
            "$OBSERVER,",
            """"kollect":{"metric":{"name":"http.requests"}}}""",
            LINE_END,
        ).joinToString(separator = "")
        EcsLine.of(record = EVENT_RECORD, device = DEVICE) shouldBe expected
    }

    test("leaves the outcome out of an event record without one") {
        val line = EcsLine.of(record = EVENT_RECORD.copy(outcome = null), device = DEVICE)
        line.contains(""""severity":6}""") shouldBe true
    }

    test("writes a non-finite number as JSON null") {
        val fields = listOf(SiemField.Decimal(name = "value", value = Double.NaN))
        val line = EcsLine.of(record = metricRecord(fields), device = DEVICE)
        line.endsWith(listOf(""""kollect":{"value":null}}""", LINE_END).joinToString(separator = "")) shouldBe true
    }

    test("renders a metric record as one CEF line") {
        val expected = listOf(
            "CEF:0|Acme|billing|4.2.0|metric|Metric point|0|rt=1700000000500 ",
            "kollect.label.method=GET kollect.label.http.route=/a kollect.metric.name=http.requests ",
            "kollect.metric.kind=Counter kollect.metric.value=12",
            LINE_END,
        ).joinToString(separator = "")
        CefLine.of(record = metricRecord(METRIC_FIELDS), device = DEVICE) shouldBe expected
    }

    test("renders an event record as CEF") {
        val expected = listOf(
            "CEF:0|Acme|billing|4.2.0|family-overflowed|Family overflowed|6|rt=1700000000500 ",
            "kollect.metric.name=http.requests",
            LINE_END,
        ).joinToString(separator = "")
        CefLine.of(record = EVENT_RECORD, device = DEVICE) shouldBe expected
    }

    test("escapes the device in both formats") {
        val device = Device(vendor = """A|c\me""", product = "billing", version = "4.2.0")
        val record = metricRecord(METRIC_FIELDS)
        CefLine.of(record = record, device = device).startsWith("""CEF:0|A\|c\\me|billing|""") shouldBe true
        EcsLine.of(record = record, device = device).contains(""""vendor":"A|c\\me"""") shouldBe true
    }

    test("escapes hostile text in ECS keys and values and in CEF values only") {
        val hostile = listOf("""a=b""", """c"d""").joinToString(separator = LINE_END)
        val fields = listOf(SiemField.Text(name = """k"ey""", value = hostile))
        val record = metricRecord(fields)
        val ecs = EcsLine.of(record = record, device = DEVICE)
        val cef = CefLine.of(record = record, device = DEVICE)
        ecs.contains(""""k\"ey":"a=b\nc\"d"""") shouldBe true
        cef.contains(listOf("""=a\=b\nc"d""", LINE_END).joinToString(separator = "")) shouldBe true
    }
})
