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

import com.davils.kollect.otlp.Resource
import kotlinx.coroutines.CoroutineScope

/**
 * Creates and starts an exporter that sends ended spans through [transport]; hand it to
 * [com.davils.kollect.core.trace.spanRecorder] as its sink.
 *
 * @param scope the scope the exporter runs on; cancelling it stops the exporter without sending.
 * @param resource the resource of the process.
 * @param transport sends the requests, to the traces endpoint of the receiver.
 * @param configure sets the interval, limits, entropy, observer and logging.
 * @return the running exporter.
 * @since 3.1.0
 */
public fun spanExporter(
    scope: CoroutineScope,
    resource: Resource,
    transport: Transport,
    configure: SpanExporterBuilder.() -> Unit = {},
): SpanExporter {
    val builder = SpanExporterBuilder().apply(configure)
    return SpanExporter(scope = scope, resource = resource, transport = transport, builder = builder)
}
