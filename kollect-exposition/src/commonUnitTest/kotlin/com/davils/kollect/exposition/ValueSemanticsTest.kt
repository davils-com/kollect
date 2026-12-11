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

package com.davils.kollect.exposition

import com.davils.kollect.core.name.MetricName
import com.davils.kollect.exposition.fixture.checkValue
import com.davils.kore.core.annotation.DavilsInternal
import io.kotest.core.spec.style.FunSpec

private val name: MetricName = MetricName.of("queue.size")
private val otherName: MetricName = MetricName.of("queue.length")

class ValueSemanticsTest : FunSpec({
    test("refused families compare by every part") {
        checkValue(
            RefusedFamily(name, FamilyProblem.InvalidText) to
                RefusedFamily(name, FamilyProblem.InvalidText),
            RefusedFamily(otherName, FamilyProblem.InvalidText),
            RefusedFamily(name, FamilyProblem.NameCollision),
        )
    }
})
