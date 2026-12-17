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

package com.movtery.zalithlauncher.game.account.wardrobe.skin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.get
import java.io.Closeable

private val PNG_SIGNATURE = byteArrayOf(
    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
)
private val IHDR_TYPE = byteArrayOf(0x49, 0x48, 0x44, 0x52)
private const val PNG_IHDR_SIZE = 33

// ARGB 解码最多分配约 16 MB 像素数据，拒绝伪造的超大尺寸
private const val MAX_SKIN_PIXELS = 4 * 1024 * 1024

/** 完整解码后的皮肤校验结果 */
data class ValidatedSkinPng(
    /** 皮肤类型 */
    val type: SkinType,
    /** 是否满足细臂透明区域特征，旧版始终为 false */
    val isSlim: Boolean,
    /** PNG 原始像素宽度 */
    val width: Int,
    /** PNG 原始像素高度 */
    val height: Int,
    /** 是否为高清皮肤，是否超过标准 64 像素宽度 */
    val isHd: Boolean
)

/** 皮肤签名、尺寸、比例或像素内容不符合要求 */
class InvalidSkinException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

internal interface DecodedSkinPng : Closeable {
    val width: Int
    val height: Int
    fun getPixel(x: Int, y: Int): Int
}

/** 校验 PNG 签名、比例和完整像素内容，并识别臂型与高清皮肤 */
fun validateSkinPng(png: ByteArray): ValidatedSkinPng = validateSkinPng(png, ::decodeAndroidSkinPng)

internal fun validateSkinPng(
    png: ByteArray,
    decoder: (ByteArray) -> DecodedSkinPng
): ValidatedSkinPng {
    if (png.size < PNG_SIGNATURE.size || !PNG_SIGNATURE.indices.all { png[it] == PNG_SIGNATURE[it] }) {
        throw InvalidSkinException("Not a PNG file")
    }

    val dimensions = readPngDimensions(png)
    val type = skinTypeForDimensions(dimensions.width, dimensions.height)
    val decoded = try {
        decoder(png)
    } catch (e: InvalidSkinException) {
        throw e
    } catch (e: Exception) {
        throw InvalidSkinException("Unable to decode skin PNG", e)
    } catch (e: OutOfMemoryError) {
        throw InvalidSkinException("Not enough memory to decode skin PNG", e)
    }

    return try {
        decoded.use { image ->
            if (image.width != dimensions.width || image.height != dimensions.height) {
                throw InvalidSkinException("Decoded skin dimensions do not match the PNG header")
            }
            val isSlim = type == SkinType.DualLayer && image.isSlim()
            ValidatedSkinPng(
                type = type,
                isSlim = isSlim,
                width = dimensions.width,
                height = dimensions.height,
                isHd = dimensions.width > 64
            )
        }
    } catch (e: InvalidSkinException) {
        throw e
    } catch (e: Exception) {
        throw InvalidSkinException("Unable to read decoded skin pixels", e)
    }
}

/** 按 1:1 或 2:1 比例判定皮肤类型，并限制最小宽度与总像素数 */
internal fun skinTypeForDimensions(width: Int, height: Int): SkinType {
    if (width < 64 || height <= 0) {
        throw InvalidSkinException("Skin must be at least 64 pixels wide")
    }
    if (width.toLong() * height.toLong() > MAX_SKIN_PIXELS) {
        throw InvalidSkinException("Skin exceeds the pixel decoding limit")
    }
    return when {
        width == height -> SkinType.DualLayer
        width.toLong() == height.toLong() * 2L -> SkinType.Classic
        else -> throw InvalidSkinException("Skin must have a 1:1 or 2:1 aspect ratio")
    }
}

private data class PngDimensions(val width: Int, val height: Int)

private fun readPngDimensions(png: ByteArray): PngDimensions {
    if (png.size < PNG_IHDR_SIZE ||
        png.readBigEndianInt(8) != 13 ||
        !IHDR_TYPE.indices.all { png[12 + it] == IHDR_TYPE[it] }
    ) {
        throw InvalidSkinException("Invalid PNG header")
    }
    return PngDimensions(
        width = png.readBigEndianInt(16),
        height = png.readBigEndianInt(20)
    )
}

private fun ByteArray.readBigEndianInt(offset: Int): Int {
    var value = 0
    repeat(4) { index ->
        value = (value shl 8) or (this[offset + index].toInt() and 0xFF)
    }
    return value
}

private fun decodeAndroidSkinPng(png: ByteArray): DecodedSkinPng {
    val options = BitmapFactory.Options().apply {
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inScaled = false
    }
    val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size, options)
        ?: throw InvalidSkinException("Unable to decode skin PNG")
    return AndroidDecodedSkinPng(bitmap)
}

private class AndroidDecodedSkinPng(private val bitmap: Bitmap) : DecodedSkinPng {
    override val width: Int get() = bitmap.width
    override val height: Int get() = bitmap.height

    override fun getPixel(x: Int, y: Int): Int = bitmap[x, y]

    override fun close() = bitmap.recycle()
}

private fun DecodedSkinPng.isSlim(): Boolean {
    fun scaledRange(range: IntRange): IntRange {
        // 按 64x64 模板缩放区域边界，并覆盖边界上的部分像素。
        val first = range.first * width / 64
        val endExclusive = ((range.last + 1) * width + 63) / 64
        return first until endExclusive
    }

    fun isTransparent(xRange: IntRange, yRange: IntRange): Boolean =
        yRange.all { y -> xRange.all { x -> getPixel(x, y) ushr 24 == 0 } }

    return isTransparent(scaledRange(50..51), scaledRange(16..19)) &&
            isTransparent(scaledRange(54..55), scaledRange(20..31)) &&
            isTransparent(scaledRange(42..43), scaledRange(48..51)) &&
            isTransparent(scaledRange(46..47), scaledRange(52..63))
}
