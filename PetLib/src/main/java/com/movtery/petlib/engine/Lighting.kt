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

import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin


/** 方向光照参数。角度单位为度，亮度/柔和度为百分比。 */
data class LightingParams(
    val azimuth: Float = 20f,
    val elevation: Float = 35f,
    val brightness: Float = 100f,
    val softness: Float = 50f,
)

internal const val LIGHT_LEVELS: Int = 128
internal const val LIGHT_RANGE: Float = 1.5f
internal const val LIGHT_FLOOR: Float = 0.35f

/** 方向光照，朗伯明暗带 + sRGB 精确的量化查表着色。 */
class Lighting(params: LightingParams) {
    private var signature: IntArray = IntArray(4)

    /** 128 级 × 3 通道 × 256 档灰度映射 */
    private var levels: Array<Array<ByteArray>> = emptyArray()
    private var direction: Vec3 = Vec3(0f, 0f, 1f)
    private var contrast: Float = 1f
    private var brightness: Float = 1f

    init {
        prepare(params)
    }

    /** 参数未变时复用既有查表，避免逐帧重建。 */
    fun prepare(p: LightingParams) {
        val signature = intArrayOf(
            p.azimuth.toBits(),
            p.elevation.toBits(),
            p.brightness.toBits(),
            p.softness.toBits(),
        )
        if (signature.contentEquals(this.signature) && levels.isNotEmpty()) {
            return
        }
        val forward = Vec3(30f, 23f, 70f).normalize()
        val right = Vec3.Y.cross(forward).normalize()
        val up = forward.cross(right)
        val az = p.azimuth.toRadiansF()
        val el = p.elevation.toRadiansF()
        direction = (
            forward * (cos(el) * cos(az)) +
                right * (cos(el) * sin(az)) +
                up * sin(el)
            ).normalize()
        // 柔和度将朗伯明暗带的对比向平灰收敛。
        contrast = 2.6f + (0.6f - 2.6f) * (p.softness / 100f).coerceIn(0f, 1f)
        brightness = p.brightness / 100f
        levels = Array(LIGHT_LEVELS) { level ->
            val shade = level.toFloat() / (LIGHT_LEVELS - 1).toFloat() * LIGHT_RANGE
            val lut = arrayOf(ByteArray(256), ByteArray(256), ByteArray(256))
            for (v in 0 until 256) {
                val c = v / 255f
                val linear = if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
                val l = (linear * shade).coerceAtMost(1f)
                val out = if (l <= 0.0031308f) {
                    l * 12.92f
                } else {
                    1.055f * l.pow(1f / 2.4f) - 0.055f
                }
                val value = (out * 255f + 0.5f).toInt().toByte()
                for (ch in 0 until 3) {
                    lut[ch][v] = value
                }
            }
            lut
        }
        this.signature = signature
    }

    /** 世界空间法线 → 明暗系数。 */
    fun shade(worldNormal: Vec3): Float {
        val t = (worldNormal.dot(direction) + 1f) * 0.5f
        val clamped = (0.5f + (t - 0.5f) * contrast).coerceIn(0f, 1f)
        return (LIGHT_FLOOR + (1f - LIGHT_FLOOR) * clamped) * brightness
    }

    /** 按明暗系数取 3×256 量化查表。 */
    fun lut(shade: Float): Array<ByteArray> {
        val level = roundHalfAway((shade / LIGHT_RANGE) * (LIGHT_LEVELS - 1).toFloat())
            .coerceIn(0f, (LIGHT_LEVELS - 1).toFloat()).toInt()
        return levels[level]
    }

    // GPU 路径访问器

    fun signature(): IntArray = signature.copyOf()

    fun levels(): Array<Array<ByteArray>> = levels

    fun direction(): Vec3 = direction

    fun contrast(): Float = contrast

    fun brightness(): Float = brightness

    /** GPU 上传用的平铺 LUT：x = 颜色值，y = level*3 + 通道。 */
    fun flatLevels(): ByteArray {
        val out = ByteArray(LIGHT_LEVELS * 3 * 256)
        for (level in 0 until LIGHT_LEVELS) {
            for (ch in 0 until 3) {
                val src = levels[level][ch]
                val dst = (level * 3 + ch) * 256
                src.copyInto(out, dst)
            }
        }
        return out
    }
}
