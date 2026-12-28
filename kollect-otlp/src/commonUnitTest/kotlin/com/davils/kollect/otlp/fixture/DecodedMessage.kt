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

package com.davils.kollect.otlp.fixture

import com.davils.kollect.core.Payload

private const val VARINT: Int = 0
private const val FIXED64: Int = 1
private const val LENGTH: Int = 2
private const val FIXED32: Int = 5
private const val WIRE_BITS: Int = 3
private const val WIRE_MASK: Long = 0x7L
private const val VARINT_BITS: Int = 7
private const val VARINT_MASK: Long = 0x7FL
private const val BYTE_MASK: Long = 0xFFL
private const val BITS_PER_BYTE: Int = 8

internal class DecodedMessage(private val bytes: ByteArray) {
    private var position: Int = 0
    private val fields: List<DecodedField> = buildList { while (position < bytes.size) add(nextField()) }

    val text: String get() = bytes.toHexString()

    val numbers: Set<Int> get() = fields.map(DecodedField::number).toSet()

    fun messages(number: Int): List<DecodedMessage> = blobs(number).map(::DecodedMessage)

    fun message(number: Int): DecodedMessage = messages(number).single()

    fun texts(number: Int): List<String> = blobs(number).map { blob -> blob.decodeToString() }

    fun hex(number: Int): List<String> = blobs(number).map { blob -> blob.toHexString() }

    fun varints(number: Int): List<Long> = fieldsOf(number, VARINT).map(DecodedField::value)

    fun fixed64(number: Int): List<Long> = fieldsOf(number, FIXED64).map(DecodedField::value)

    fun fixed32(number: Int): List<Long> = fieldsOf(number, FIXED32).map(DecodedField::value)

    private fun blobs(number: Int): List<ByteArray> = fieldsOf(number, LENGTH).map(DecodedField::blob)

    private fun fieldsOf(number: Int, wireType: Int): List<DecodedField> {
        val found = fields.filter { field -> field.number == number }
        return found.onEach { field -> check(field.wireType == wireType) { "field $number has another wire type" } }
    }

    private fun nextField(): DecodedField {
        val tag = varint()
        val wireType = (tag and WIRE_MASK).toInt()
        val width = Int.SIZE_BYTES.takeIf { wireType == FIXED32 } ?: Long.SIZE_BYTES
        val isVarint = wireType == VARINT || wireType == LENGTH
        val value = varintOrNull(isVarint) ?: fixed(width)
        val length = value.toInt().takeIf { wireType == LENGTH } ?: 0
        val blob = bytes.copyOfRange(fromIndex = position, toIndex = position + length)
        position += blob.size
        return DecodedField(number = (tag shr WIRE_BITS).toInt(), wireType = wireType, value = value, blob = blob)
    }

    private fun varintOrNull(isVarint: Boolean): Long? {
        if (!isVarint) return null
        return varint()
    }

    private fun varint(): Long {
        var value = 0L
        var shift = 0
        var isMore = true
        while (isMore) {
            val byte = bytes[position++].toLong() and BYTE_MASK
            value = value or (byte and VARINT_MASK shl shift)
            shift += VARINT_BITS
            isMore = byte > VARINT_MASK
        }
        return value
    }

    private fun fixed(width: Int): Long {
        val value = (0 until width).sumOf { index ->
            bytes[position + index].toLong() and BYTE_MASK shl index * BITS_PER_BYTE
        }
        position += width
        return value
    }
}

internal fun Payload.decoded(): DecodedMessage = DecodedMessage(copyBytes())
