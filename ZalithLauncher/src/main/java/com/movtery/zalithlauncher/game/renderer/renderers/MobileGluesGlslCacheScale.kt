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

package com.movtery.zalithlauncher.game.renderer.renderers

import com.movtery.zalithlauncher.game.renderer.config.NumberSliderMapping
import kotlin.math.pow
import kotlin.math.roundToInt

/** GLSL 缓存滑块的档位与 MiB 换算，参考 MobileGlues 插件（https://github.com/MobileGL-Dev/MobileGlues-plugin/blob/60bf5134cb853db98d5c0071a803616892166232/app/src/main/java/com/fcl/plugin/mobileglues/settings/GlslCacheScale.kt） */
internal object MobileGluesGlslCacheScale : NumberSliderMapping {
    private const val RAM_DIVISOR = 16L
    private const val MIN_UPPER_BOUND_MIB = 64L
    private const val MAX_UPPER_BOUND_MIB = 8192L
    private const val POSITION_COUNT = 200
    private const val CURVE = 2.0

    override val positionRange: ClosedFloatingPointRange<Float> = 0f..POSITION_COUNT.toFloat()
    override val steps: Int = POSITION_COUNT - 1

    fun baseCeiling(totalRamBytes: Long): Int =
        (totalRamBytes / (RAM_DIVISOR * 1024 * 1024))
            .coerceIn(MIN_UPPER_BOUND_MIB, MAX_UPPER_BOUND_MIB)
            .toInt()

    override fun ceiling(currentValue: Int, totalRamBytes: Long): Int =
        maxOf(baseCeiling(totalRamBytes), currentValue)

    override fun toPosition(value: Int, ceiling: Int): Float {
        if (value <= 0) return 0f
        if (ceiling <= 1) return POSITION_COUNT.toFloat()
        val ratio = ((value - 1).toDouble() / (ceiling - 1)).coerceIn(0.0, 1.0)
        val position = ratio.pow(1.0 / CURVE) * (POSITION_COUNT - 1)
        return (1 + position.roundToInt()).coerceIn(1, POSITION_COUNT).toFloat()
    }

    override fun toValue(position: Float, ceiling: Int): Int {
        val mebibytes = mebibytesAt(position.roundToInt(), ceiling)
        return if (mebibytes > 0) mebibytes else -1
    }

    fun mebibytesAt(position: Int, ceiling: Int): Int {
        if (position <= 0) return 0
        if (ceiling <= 1) return ceiling
        val ratio = (position - 1).toDouble() / (POSITION_COUNT - 1)
        return (1 + (ceiling - 1) * ratio.pow(CURVE))
            .roundToInt()
            .coerceIn(1, ceiling)
    }
}
