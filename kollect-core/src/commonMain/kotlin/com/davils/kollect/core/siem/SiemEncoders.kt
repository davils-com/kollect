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

/**
 * Creates a SIEM encoder.
 *
 * @param configure sets the device, which is required, and the limits, redaction and logging.
 * @return the encoder.
 * @throws IllegalStateException if [configure] sets no device.
 * @since 2.1.0
 */
public fun siemEncoder(configure: SiemEncoderBuilder.() -> Unit): SiemEncoder {
    val builder = SiemEncoderBuilder().apply(configure)
    val device = checkNotNull(builder.device) { "A SIEM encoder needs a device" }
    return SiemEncoder(
        device = device,
        limits = builder.limits,
        redaction = builder.redaction,
        logging = builder.logging,
    )
}
