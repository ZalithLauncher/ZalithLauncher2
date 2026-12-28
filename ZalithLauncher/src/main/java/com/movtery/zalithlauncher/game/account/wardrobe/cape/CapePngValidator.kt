/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.account.wardrobe.cape

import android.graphics.BitmapFactory

private val CAPE_PNG_SIGNATURE = byteArrayOf(
    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
)
private val CAPE_IHDR_TYPE = byteArrayOf(0x49, 0x48, 0x44, 0x52)
private const val CAPE_IHDR_TOTAL_SIZE = 33

/** ARGB 解码最多分配约 16 MB 像素数据，拒绝伪造的超大尺寸 */
private const val MAX_CAPE_PIXELS = 4 * 1024 * 1024
private const val MIN_CAPE_SIDE = 32

/** 完整解码后的披风校验结果 */
data class ValidatedCapePng(
    val width: Int,
    val height: Int
)

/** 披风签名、尺寸、比例或像素内容不符合要求 */
class InvalidCapeException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

/** 校验披风 PNG 的签名、比例、尺寸下限与可解码性；接受 1:1 或 2:1。 */
fun validateCapePng(png: ByteArray): ValidatedCapePng = validateCapePng(png) {
    BitmapFactory.decodeByteArray(it, 0, it.size) != null
}

internal fun validateCapePng(
    png: ByteArray,
    decodable: (ByteArray) -> Boolean
): ValidatedCapePng {
    if (png.size < CAPE_IHDR_TOTAL_SIZE ||
        !CAPE_PNG_SIGNATURE.indices.all { png[it] == CAPE_PNG_SIGNATURE[it] }
    ) {
        throw InvalidCapeException("Not a PNG file")
    }
    if (!CAPE_IHDR_TYPE.indices.all { png[12 + it] == CAPE_IHDR_TYPE[it] }) {
        throw InvalidCapeException("PNG missing IHDR chunk")
    }
    val width = readInt(png, 16)
    val height = readInt(png, 20)
    if (width <= 0 || height <= 0) throw InvalidCapeException("Invalid cape dimensions")
    if (width != height && width != height * 2) {
        throw InvalidCapeException("Cape must use a 1:1 or 2:1 aspect ratio")
    }
    if (width.toLong() * height > MAX_CAPE_PIXELS) throw InvalidCapeException("Cape is too large")
    if (minOf(width, height) < MIN_CAPE_SIDE) throw InvalidCapeException("Cape is too small")
    val decoded = try {
        decodable(png)
    } catch (e: InvalidCapeException) {
        throw e
    } catch (e: Exception) {
        throw InvalidCapeException("Unable to decode cape PNG", e)
    } catch (e: OutOfMemoryError) {
        throw InvalidCapeException("Not enough memory to decode cape PNG", e)
    }
    if (!decoded) throw InvalidCapeException("Unable to decode cape PNG")
    return ValidatedCapePng(width, height)
}

private fun readInt(png: ByteArray, offset: Int): Int {
    return (png[offset].toInt() and 0xFF shl 24) or
            (png[offset + 1].toInt() and 0xFF shl 16) or
            (png[offset + 2].toInt() and 0xFF shl 8) or
            (png[offset + 3].toInt() and 0xFF)
}
