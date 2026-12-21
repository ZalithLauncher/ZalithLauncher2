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

import com.movtery.petlib.ArmModel

/** 单张模型纹理（皮肤或披风）。像素按 RGBA 平铺，供光栅化逐像素查表直接索引。 */
class Texture(val width: Int, val height: Int, val pixels: ByteArray) {
    /**
     * 是否含半透明像素（可渲染区间 16..254）
     * 半透明网格须在全部不透明几何之后按远→近混合且不写深度
     */
    val hasTranslucency: Boolean = run {
        var alpha = 3
        while (alpha < pixels.size) {
            if ((pixels[alpha].toInt() and 0xFF) in 16..254) return@run true
            alpha += 4
        }
        false
    }

    init {
        require(width > 0 && height > 0) { "Texture dimensions must be positive." }
        require(pixels.size == width * height * 4) { "Texture pixel buffer size mismatch." }
    }

    override fun toString(): String = "Texture(width=$width, height=$height)"

    companion object {
        /** 解码 PNG 纹理（PNG 魔数由调用方先行校验）。 */
        fun decode(bytes: ByteArray): Texture {
            val image = decodeImage(bytes)
            return Texture(image.width, image.height, image.pixels)
        }

        /** 按内容嗅探解码（PNG/JPEG），供 glTF 内嵌贴图使用。 */
        fun decodeAny(bytes: ByteArray): Texture = decode(bytes)

        private fun decodeImage(bytes: ByteArray): RgbaImage {
            val image = PetEngine.requireDecoder().decode(bytes)
                ?: throw IllegalArgumentException("Failed to decode image.")
            return image
        }
    }
}

/** 解析后的皮肤：纹理、是否旧版 64×32、臂型。 */
class Skin(val texture: Texture, val legacy: Boolean, val arm: ArmModel) {
    companion object {
        /**
         * 解析并处理皮肤：比例校验、旧版 64×32 布局的现代化与下层不透明化。
         * 臂型取显式指定值；未指定时按纹理自动检测（旧版皮肤恒为经典）。
         */
        fun load(bytes: ByteArray, arm: ArmModel?): Skin {
            if (!startsWithPngMagic(bytes)) {
                throw IllegalArgumentException("Please select a PNG skin.")
            }
            if (bytes.size < 24) {
                throw IllegalArgumentException("PNG file is incomplete.")
            }
            val (w, h) = ihdrSize(bytes)
            // u32 语义在 Long 域比较，溢出与超 Int 尺寸的比例同样拒绝
            if (w == 0L || (h != w && h * 2 != w)) {
                throw IllegalArgumentException(
                    "Skin must be a square or 2:1 width-to-height PNG."
                )
            }
            val decoded = Texture.decode(bytes).let { RgbaImage(it.width, it.height, it.pixels) }
            val legacy = h * 2 == w
            val resolvedArm = arm ?: if (legacy) ArmModel.Classic else detectArm(decoded)
            var image = decoded
            if (legacy) {
                // 旧版帽条整片不透明视为有效帽子数据，强制清空透明
                val (xs, ys) = layoutRect(32, 0, 32, 16, image.width)
                var transparent = false
                for (y in ys) {
                    if (transparent) break
                    for (x in xs) {
                        if (image.alphaAt(x, y) < 128) {
                            transparent = true
                            break
                        }
                    }
                }
                if (!transparent) {
                    for (y in ys) {
                        for (x in xs) {
                            image.setAlphaAt(x, y, 0)
                        }
                    }
                }
                image = modernizeLegacy(image)
            }
            // 基础层不允许透明：强行补齐头/身/臂/腿所在行（重排后的左肢区域
            // 已由右肢镜像填充，此步为幂操作）。
            val regions = arrayOf(intArrayOf(0, 0, 32, 16), intArrayOf(0, 16, 56, 16), intArrayOf(16, 48, 32, 16))
            for ((x, y, rw, rh) in regions) {
                val (xs, ys) = layoutRect(x, y, rw, rh, image.width)
                for (yy in ys) {
                    for (xx in xs) {
                        image.setAlphaAt(xx, yy, 255)
                    }
                }
            }
            return Skin(Texture(image.width, image.height, image.pixels), legacy, resolvedArm)
        }
    }
}

/** 从 PNG 魔数后的 IHDR 读取宽高（大端，无符号）。 */
internal fun ihdrSize(bytes: ByteArray): Pair<Long, Long> {
    val w = ((bytes[16].toLong() and 0xFF) shl 24) or
        ((bytes[17].toLong() and 0xFF) shl 16) or
        ((bytes[18].toLong() and 0xFF) shl 8) or
        (bytes[19].toLong() and 0xFF)
    val h = ((bytes[20].toLong() and 0xFF) shl 24) or
        ((bytes[21].toLong() and 0xFF) shl 16) or
        ((bytes[22].toLong() and 0xFF) shl 8) or
        (bytes[23].toLong() and 0xFF)
    return w to h
}

/** 把 64×64 标准布局中的矩形映射到任意等比例纹理。 */
internal fun layoutRect(
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    size: Int,
): Pair<IntRange, IntRange> {
    val start = { v: Int -> (v.toLong() * size / 64).toInt() }
    val end = { v: Int -> ((v.toLong() * size + 63) / 64).toInt() }
    return (start(x) until end(x + w)) to (start(y) until end(y + h))
}

/**
 * 旧版 64×32 布局重排为现代 64×64 方形：上半原样复制；右肢基础层
 * 按面级拷贝填充左肢基础区域；左肢外层区域保持透明（旧版无外层数据）。
 *
 * 翻转规则对齐旧渲染器的镜像语义（几何 x 翻转 + UV 区域不变）：
 * 前/后/上/下面的 u 轴沿 x，镜像后水平翻转；内/外侧面的 u 轴沿 z，
 * 镜像不改变方向，故不翻转。
 */
internal fun modernizeLegacy(image: RgbaImage): RgbaImage {
    val (w, h) = image.width to image.height
    val out = RgbaImage(w, w, ByteArray(w * w * 4))
    val pixel = ByteArray(4)
    // 上半原样复制
    for (y in 0 until h) {
        for (x in 0 until w) {
            image.rgbaAt(x, y, pixel)
            out.setPixel(x, y, pixel)
        }
    }
    // (src_x, src_y, dst_x, dst_y, 面宽, 面高)：全部水平翻转
    // （角点级核对：镜像几何使所有面的采样 u 方向反向）。
    val copies = arrayOf(
        intArrayOf(4, 16, 20, 48, 4, 4),   // 腿顶
        intArrayOf(8, 16, 24, 48, 4, 4),   // 腿底
        intArrayOf(0, 20, 24, 52, 4, 12),  // 腿外侧
        intArrayOf(4, 20, 20, 52, 4, 12),  // 腿前
        intArrayOf(8, 20, 16, 52, 4, 12),  // 腿内侧
        intArrayOf(12, 20, 28, 52, 4, 12), // 腿后
        intArrayOf(44, 16, 36, 48, 4, 4),  // 臂顶
        intArrayOf(48, 16, 40, 48, 4, 4),  // 臂底
        intArrayOf(40, 20, 40, 52, 4, 12), // 臂外侧
        intArrayOf(44, 20, 36, 52, 4, 12), // 臂前
        intArrayOf(48, 20, 32, 52, 4, 12), // 臂内侧
        intArrayOf(52, 20, 44, 52, 4, 12), // 臂后
    )
    for (spec in copies) {
        val sx = spec[0]
        val sy = spec[1]
        val dx = spec[2]
        val dy = spec[3]
        val fw = spec[4]
        val fh = spec[5]
        val (srcX, srcY) = layoutRect(sx, sy, fw, fh, w)
        val (dstX, dstY) = layoutRect(dx, dy, fw, fh, w)
        val srcW = srcX.endInclusive - srcX.first + 1
        val srcH = srcY.endInclusive - srcY.first + 1
        val dstW = dstX.endInclusive - dstX.first + 1
        val dstH = dstY.endInclusive - dstY.first + 1
        if (srcW == 0 || srcH == 0 || dstW == 0 || dstH == 0) {
            continue
        }
        var yy = 0
        for (y in dstY) {
            val sy2 = srcY.first + yy * srcH / dstH
            var xx = 0
            for (x in dstX) {
                val sx2 = srcX.endInclusive - xx * srcW / dstW
                image.rgbaAt(sx2, sy2, pixel)
                out.setPixel(x, y, pixel)
                xx++
            }
            yy++
        }
    }
    return out
}

/** 披风纹理：宽:高 = 2:1 的 PNG，不限制文件或像素尺寸。 */
fun loadCape(bytes: ByteArray): Texture {
    if (!startsWithPngMagic(bytes)) {
        throw IllegalArgumentException("Please select a PNG cape.")
    }
    if (bytes.size < 24) {
        throw IllegalArgumentException("PNG file is incomplete.")
    }
    val (w, h) = ihdrSize(bytes)
    if (w == 0L || w % 2 != 0L || h != w / 2) {
        throw IllegalArgumentException("Cape must be a PNG with a 2:1 width-to-height ratio.")
    }
    return Texture.decode(bytes)
}

/** slim 臂型自动检测。 */
internal fun detectArm(image: RgbaImage): ArmModel {
    // 经典 4px 臂型在 64×64 布局中存在四块冗余条带（通常）
    val regions = arrayOf(
        intArrayOf(50, 16, 2, 4),
        intArrayOf(54, 20, 2, 12),
        intArrayOf(42, 48, 2, 4),
        intArrayOf(46, 52, 2, 12),
    )
    var allBlack = true
    var allWhite = true
    for ((x, y, w, h) in regions) {
        val (xs, ys) = layoutRect(x, y, w, h, image.width)
        for (yy in ys) {
            for (xx in xs) {
                val base = image.index(xx, yy)
                val r = image.pixels[base].toInt() and 0xFF
                val g = image.pixels[base + 1].toInt() and 0xFF
                val b = image.pixels[base + 2].toInt() and 0xFF
                val a = image.pixels[base + 3].toInt() and 0xFF
                if (a != 255) return ArmModel.Slim
                val black = r == 0 && g == 0 && b == 0
                val white = r == 255 && g == 255 && b == 255
                allBlack = allBlack && black
                allWhite = allWhite && white
            }
        }
    }
    return if (allBlack || allWhite) ArmModel.Slim else ArmModel.Classic
}
