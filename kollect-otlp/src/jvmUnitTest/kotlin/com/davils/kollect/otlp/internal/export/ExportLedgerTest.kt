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

package com.davils.kollect.otlp.internal.export

import com.davils.kollect.otlp.export.DropReason
import com.davils.kollect.otlp.export.ExportAccounting
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import kotlin.concurrent.thread

private const val REQUESTS: Int = 200_000
private const val POINTS: Long = 3L

private fun ExportAccounting.isBalanced(): Boolean {
    val settled = delivered + rejected + dropped.values.sum()
    return pending >= 0L && produced == settled + pending
}

private fun ExportLedger.settleRequests() {
    repeat(REQUESTS) {
        produced(POINTS)
        delivered(points = POINTS, rejectedPoints = 1L)
        produced(POINTS)
        dropped(POINTS, DropReason.QueueFull)
    }
}

class ExportLedgerTest : FunSpec({
    test("an account taken while a request is settled still adds up") {
        val ledger = ExportLedger()
        val worker = thread { ledger.settleRequests() }
        val accounts = generateSequence { ledger.accounting().takeIf { worker.isAlive } }
        accounts.firstOrNull { account -> !account.isBalanced() } shouldBe null
        worker.join()
        ledger.accounting().pending shouldBe 0L
    }
})
