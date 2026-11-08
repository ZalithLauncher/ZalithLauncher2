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

package com.movtery.zalithlauncher.note_weaver.audio

import com.movtery.zalithlauncher.note_weaver.audio.effects.MasterEffectsConfig


/** 提交给混音线程的播放控制命令，由混音线程单点消费 */
sealed interface PlayerCommand

/**
 * 装载谱面
 * @param timeline 被装载的谱面的时间线
 * @param samples 被装载的谱面的音源表
 * @param autoPlay 装在完成后是否立即播放
 */
class LoadCommand(
    val timeline: SongTimeline,
    val samples: Map<Int, DecodedSample?>,
    val autoPlay: Boolean = false,
) : PlayerCommand

/** 播放命令 */
data object PlayCommand : PlayerCommand

/** 暂停命令 */
data object PauseCommand : PlayerCommand

/** 跳转到指定 tick */
class SeekCommand(val tick: Int) : PlayerCommand

/** 是否启用谱面声明的曲内循环 */
class SetLoopEnabledCommand(val enabled: Boolean) : PlayerCommand

/** 调整主音量（0-1） */
class VolumeCommand(val volume: Float) : PlayerCommand

/** 整体替换母线效果台配置，混音线程在块边界换用 */
class SetEffectsCommand(val config: MasterEffectsConfig) : PlayerCommand

/** 释放 */
data object ReleaseCommand : PlayerCommand