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

/** 低通/高通滤波参数 */
data class FilterConfig(
    val enabled: Boolean = false,
    /** 低通截止频率 Hz，默认接近直通 */
    val lowpassHz: Float = 20_000f,
    /** 高通截止频率 Hz，默认接近直通 */
    val highpassHz: Float = 20f,
)

/** 回声/延迟参数 */
data class EchoConfig(
    val enabled: Boolean = false,
    /** 延迟时长，自由毫秒 */
    val delayMs: Float = 250f,
    /** 反馈量 0~0.9，决定回声重复次数 */
    val feedback: Float = 0.2f,
    /** 湿声比例 0~1，干声始终直通 */
    val wet: Float = 0.15f,
)

/** Freeverb 混响参数 */
data class ReverbConfig(
    val enabled: Boolean = false,
    /** 房间大小 0~1，对应梳状反馈深度 */
    val roomSize: Float = 0.8f,
    /** 阻尼 0~1，越大高频衰减越快 */
    val damping: Float = 0.15f,
    /** 湿声比例 0~1，干声始终直通 */
    val wet: Float = 0.1f,
)

/**
 * 母线效果台配置快照
 * @param filter 滤波效果
 * @param echo 回声效果
 * @param reverb 混响效果
 */
data class MasterEffectsConfig(
    val filter: FilterConfig = FilterConfig(),
    val echo: EchoConfig = EchoConfig(),
    val reverb: ReverbConfig = ReverbConfig(),
)
