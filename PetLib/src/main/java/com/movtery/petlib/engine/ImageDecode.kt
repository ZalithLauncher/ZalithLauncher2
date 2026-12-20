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

package com.movtery.petlib.engine

/** 解码后的 RGBA8 图像，像素按每像素 4 字节平铺（R,G,B,A）。 */
class RgbaImage(val width: Int, val height: Int, val pixels: ByteArray) {
    init {
        require(width > 0 && height > 0) { "Image dimensions must be positive." }
        require(pixels.size == width * height * 4) { "Pixel buffer size mismatch." }
    }

    fun index(x: Int, y: Int): Int = (y * width + x) * 4

    /** 读取 (x, y) 处的 alpha。 */
    fun alphaAt(x: Int, y: Int): Int = pixels[index(x, y) + 3].toInt() and 0xFF

    /** 写 (x, y) 处的 alpha。 */
    fun setAlphaAt(x: Int, y: Int, alpha: Int) {
        pixels[index(x, y) + 3] = alpha.toByte()
    }

    /** 写 (x, y) 处的完整像素。 */
    fun setRgba(x: Int, y: Int, r: Int, g: Int, b: Int, a: Int) {
        val base = index(x, y)
        pixels[base] = r.toByte()
        pixels[base + 1] = g.toByte()
        pixels[base + 2] = b.toByte()
        pixels[base + 3] = a.toByte()
    }

    /** 读 (x, y) 处的完整像素到 [out]（4 字节）。 */
    fun rgbaAt(x: Int, y: Int, out: ByteArray) {
        val base = index(x, y)
        out[0] = pixels[base]
        out[1] = pixels[base + 1]
        out[2] = pixels[base + 2]
        out[3] = pixels[base + 3]
    }

    /** 把 [rgba]（4 字节）写到 (x, y)。 */
    fun setPixel(x: Int, y: Int, rgba: ByteArray) {
        val base = index(x, y)
        pixels[base] = rgba[0]
        pixels[base + 1] = rgba[1]
        pixels[base + 2] = rgba[2]
        pixels[base + 3] = rgba[3]
    }
}

/**
 * 平台图像解码器：把 PNG/JPEG 字节解码为 RGBA8 图像，失败抛异常或返回 null。
 * 引擎不绑定解码实现：设备端用 BitmapFactory，宿主测试用 ImageIO。
 */
fun interface ImageDecoder {
    fun decode(bytes: ByteArray): RgbaImage?
}

internal val PNG_MAGIC: ByteArray = byteArrayOf(
    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
)

internal fun startsWithPngMagic(bytes: ByteArray): Boolean {
    if (bytes.size < PNG_MAGIC.size) return false
    for (i in PNG_MAGIC.indices) {
        if (bytes[i] != PNG_MAGIC[i]) return false
    }
    return true
}

/** 引擎级服务：解码器注入、GPU 后端工厂的宿主。 */
internal object PetEngine {
    @Volatile
    var decoder: ImageDecoder? = null

    /** GPU 渲染后端工厂；null 表示本环境无 GPU 路径（纯 CPU 渲染）。 */
    @Volatile
    var glRendererFactory: GlRendererFactory? = null

    fun requireDecoder(): ImageDecoder =
        decoder ?: throw IllegalStateException("PetEngine decoder is not installed.")
}
