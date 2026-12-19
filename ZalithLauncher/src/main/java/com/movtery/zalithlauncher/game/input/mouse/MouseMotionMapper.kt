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
    /**
     * 累加一个事件内全部采样的位移，历史样本也在内
     * 相对轴上每个采样都是一段增量，只取当前值会丢掉同一事件里批处理的移动
     * @param historySize 历史采样数
     * @param hasRelativeX 为 true 时取相对 X 轴，否则取 AXIS_X
     * @param hasRelativeY 为 true 时取相对 Y 轴，否则取 AXIS_Y
     * @param sample 取第 index 个采样在 axis 上的值，index 等于历史采样数时取当前值
     */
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
