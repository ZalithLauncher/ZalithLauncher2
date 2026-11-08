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

/**
 * 母线效果链
 */
class MasterEffectChain(sampleRate: Int) {
    private val filter = FilterEffect(sampleRate)
    private val echo = EchoEffect(sampleRate)
    private val reverb = FreeverbEffect(sampleRate)
    private var config = MasterEffectsConfig()

    /** 应用新配置 */
    fun apply(config: MasterEffectsConfig) {
        this.config = config
        // 固定顺序进行处理
        filter.apply(config.filter) // 滤波
        echo.apply(config.echo)     // 回声
        reverb.apply(config.reverb) // 混响
    }

    fun process(bufL: FloatArray, bufR: FloatArray, frames: Int) {
        // 效果内部处理干湿淡入淡出
        filter.process(bufL, bufR, frames)  // 滤波
        echo.process(bufL, bufR, frames)    // 回声
        reverb.process(bufL, bufR, frames)  // 混响
    }

    /** 已启用的回声或混响是否仍有可闻尾音 */
    fun hasAudibleTail(): Boolean =
        (config.echo.enabled && echo.hasAudibleTail()) ||
            (config.reverb.enabled && reverb.hasAudibleTail())

    /** 清空全部效果状态；装载或 seek 后旧位置的延迟内容作废 */
    fun reset() {
        filter.reset()
        echo.reset()
        reverb.reset()
    }
}