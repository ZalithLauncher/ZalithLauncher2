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

package com.movtery.zalithlauncher.game.renderer.config

/** 一次数字滑块拖动的状态，手势期间冻结取值上限 */
class NumberSliderGesture(
    private val mapping: NumberSliderMapping,
    private val totalRamBytes: Long
) {
    var position: Float? = null
        private set
    var ceiling: Int? = null
        private set

    fun ceiling(value: Int): Int = ceiling ?: mapping.ceiling(value, totalRamBytes)

    fun positionFor(value: Int): Float = position ?: mapping.toPosition(value, ceiling(value))

    fun onPositionChange(newPosition: Float, currentValue: Int): Int {
        val gestureCeiling = ceiling ?: ceiling(currentValue).also { ceiling = it }
        position = newPosition
        return mapping.toValue(newPosition, gestureCeiling)
    }

    fun valueAt(sliderPosition: Float, currentValue: Int): Int =
        mapping.toValue(sliderPosition, ceiling(currentValue))

    fun finish() {
        position = null
        ceiling = null
    }
}
