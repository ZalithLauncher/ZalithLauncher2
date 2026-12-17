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

package com.movtery.zalithlauncher.game.input.mouse

import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize

internal object MouseMotionMapper {
    /** 相对轴的零值是有效采样。按设备支持的轴累计每个历史样本和当前值。 */
    inline fun relativeDelta(
        historySize: Int,
        hasRelativeX: Boolean,
        hasRelativeY: Boolean,
        sample: (index: Int, axis: Int) -> Float
    ): Offset {
        val xAxis = if (hasRelativeX) MotionEvent.AXIS_RELATIVE_X else MotionEvent.AXIS_X
        val yAxis = if (hasRelativeY) MotionEvent.AXIS_RELATIVE_Y else MotionEvent.AXIS_Y
        var dx = 0f
        var dy = 0f
        for (i in 0..historySize) {
            dx += sample(i, xAxis)
            dy += sample(i, yAxis)
        }
        return Offset(dx, dy)
    }

    fun movePointer(position: Offset, delta: Offset, sensitivity: Float, size: IntSize): Offset {
        return Offset(
            (position.x + delta.x * sensitivity).coerceIn(0f, size.width.toFloat()),
            (position.y + delta.y * sensitivity).coerceIn(0f, size.height.toFloat())
        )
    }
}
