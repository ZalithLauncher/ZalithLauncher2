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

package com.movtery.zalithlauncher.note_weaver.audio.effects

/** 母线效果 */
interface MasterEffect {
    /** 原位处理 [frames] 帧，处理后缓冲内容即为本效果的输出 */
    fun process(bufL: FloatArray, bufR: FloatArray, frames: Int)

    /** 清空延迟状态；装载或 seek 后旧位置的音频内容作废 */
    fun reset()

    /** 是否仍有可闻延迟输出；仅曲尾阶段查询，使用阈值避开 denormal 抗噪偏移 */
    fun hasAudibleTail(): Boolean
}

internal const val EFFECT_TAIL_THRESHOLD = 1e-4f
private const val PARAMETER_SMOOTHING_FRAMES = 480 // 10ms @48kHz

/** 块边界设置目标值，音频帧内线性趋近；首次配置可直接吸附避免不必要的开播淡入 */
internal class SmoothedFloat(initial: Float) {
    var value = initial
        private set
    var target = initial
        private set
    private var step = 0f

    fun setTarget(newTarget: Float, immediate: Boolean) {
        target = newTarget
        if (immediate) {
            value = newTarget
            step = 0f
        } else {
            step = (newTarget - value) / PARAMETER_SMOOTHING_FRAMES
        }
    }

    fun next(): Float {
        if (value == target) return value
        value = if (step > 0f) minOf(target, value + step) else maxOf(target, value + step)
        return value
    }

    fun snap() {
        value = target
        step = 0f
    }
}
