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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SkinTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    @Test
    fun loadsModernSkin() {
        val skin = Skin.load(skinPng(), null)
        assertEquals(false, skin.legacy)
        assertEquals(64, skin.texture.width)
        assertEquals(64 * 64, skin.texture.pixels.size / 4)
    }

    @Test
    fun skinAcceptsAnyProportionalDimensions() {
        val cases = listOf(
            Triple(1, 1, false),
            Triple(2, 1, true),
            Triple(100, 100, false),
            Triple(100, 50, true),
            Triple(1026, 1026, false),
            Triple(1030, 515, true),
        )
        for ((w, h, legacy) in cases) {
            val skin = Skin.load(solidPng(w, h, intArrayOf(255, 0, 0, 255)), null)
            assertEquals(legacy, skin.legacy)
            assertEquals(w, skin.texture.width)
            assertEquals(w, skin.texture.height)
        }
    }

    @Test
    fun rejectsBadDimensions() {
        var png = skinPng()
        try {
            Skin.load(solidPng(4, 3, intArrayOf(0, 0, 0, 255)), null)
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
        // 改写 IHDR 宽度字段制造比例错误
        val w = 100
        png[16] = ((w shr 24) and 0xFF).toByte()
        png[17] = ((w shr 16) and 0xFF).toByte()
        png[18] = ((w shr 8) and 0xFF).toByte()
        png[19] = (w and 0xFF).toByte()
        try {
            Skin.load(png, null)
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
    }

    @Test
    fun transparentArmStripsDetectSlim() {
        // 纯色红皮肤：避免全白命中 all_white → Slim 判定
        val image = RgbaImage(64, 64, ByteArray(64 * 64 * 4))
        for (i in image.pixels.indices step 4) {
            image.pixels[i] = 0xFF.toByte()
            image.pixels[i + 3] = 0xFF.toByte()
        }
        // 经典布局下 (50..52, 16..20) 属于右臂外侧，应为不透明；
        // 清空它即满足纤细判定的透明条件。
        for (y in 16 until 20) {
            for (x in 50 until 52) {
                image.setAlphaAt(x, y, 0)
            }
        }
        assertEquals(ArmModel.Slim, detectArm(image))
        for (y in 16 until 20) {
            for (x in 50 until 52) {
                image.setAlphaAt(x, y, 255)
            }
        }
        assertEquals(ArmModel.Classic, detectArm(image))
    }

    @Test
    fun legacySkinModernizesWithMirroredLeftLimbs() {
        // 64×32 合成皮肤：每个 4×4 面填不同颜色，验证面级镜像映射
        val img = RgbaImage(64, 32, ByteArray(64 * 32 * 4))
        for (i in img.pixels.indices step 4) {
            img.pixels[i + 3] = 0xFF.toByte()
        }
        fun face(x: Int, y: Int, w: Int, h: Int, r: Int) {
            for (yy in y until y + h) {
                for (xx in x until x + w) {
                    img.setRgba(xx, yy, r, 0, 0, 255)
                }
            }
        }
        // 右臂各面：顶/底/外/前/内/后
        face(44, 16, 4, 4, 10)
        face(48, 16, 4, 4, 20)
        face(40, 20, 4, 12, 30)
        face(44, 20, 4, 12, 40)
        face(48, 20, 4, 12, 50)
        face(52, 20, 4, 12, 60)
        val out = modernizeLegacy(img)
        assertEquals(64, out.width)
        assertEquals(64, out.height)
        // 上半原样保留
        assertEquals(0, out.pixels[0].toInt() and 0xFF)
        assertEquals(255, out.alphaAt(0, 0))
        assertEquals(40, out.pixels[out.index(44, 20)].toInt() and 0xFF)
        // 左臂前面 = 右臂前面水平翻转（逐列渐变验证翻转方向）
        val grad = RgbaImage(64, 32, ByteArray(64 * 32 * 4))
        for (i in grad.pixels.indices step 4) {
            grad.pixels[i + 3] = 0xFF.toByte()
        }
        for (xx in 0 until 4) {
            for (yy in 0 until 12) {
                // 内/外/前三条带都写入按列渐变，验证翻转方向
                grad.setRgba(44 + xx, 20 + yy, xx, 0, 0, 255)
                grad.setRgba(48 + xx, 20 + yy, xx, 0, 0, 255)
                grad.setRgba(40 + xx, 20 + yy, xx, 0, 0, 255)
            }
        }
        val out2 = modernizeLegacy(grad)
        // 左臂前面 (36,52)-(40,64)：第 xx 列应取源第 (3-xx) 列
        for (xx in 0 until 4) {
            assertEquals(
                "arm front should be mirrored",
                (3 - xx),
                out2.pixels[out2.index(36 + xx, 52)].toInt() and 0xFF,
            )
        }
        // 左臂内侧 (32,52) = 右臂内侧 (48,20) 翻转
        assertEquals(3, out2.pixels[out2.index(32, 52)].toInt() and 0xFF)
        // 左臂外侧 (40,52) = 右臂外侧 (40,20) 翻转
        assertEquals(3, out2.pixels[out2.index(40, 52)].toInt() and 0xFF)
        // 外层区域保持透明
        assertEquals(0, out2.alphaAt(48, 48))
        assertEquals(0, out2.alphaAt(0, 48))
        assertEquals(0, out2.alphaAt(16, 32))
    }

    @Test
    fun capeRejectsSkinShapes() {
        // 64×64 不满足 2:1 披风比例，尺寸门直接拒绝。
        try {
            loadCape(solidPng(64, 64, intArrayOf(255, 0, 0, 255)))
            error("must reject")
        } catch (_: IllegalArgumentException) {
        }
        assertTrue(true)
    }

    @Test
    fun capeAcceptsAnyProportionalDimensions() {
        for ((w, h) in listOf(2 to 1, 64 to 32, 1000 to 500, 4098 to 2049)) {
            val texture = loadCape(solidPng(w, h, intArrayOf(30, 60, 200, 255)))
            assertEquals(w, texture.width)
            assertEquals(h, texture.height)
            assertEquals(w * h, texture.pixels.size / 4)
        }
    }
}
