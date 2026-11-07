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

package com.movtery.zalithlauncher.note_weaver.format

/**
 * 谱面内声明的自定义乐器
 */
class NbsCustomInstrument(
    /** 在自定义乐器表中的下标，对应音符 instrument = [NbsInstrument.VANILLA_COUNT] + 该值 */
    val index: Int,
    val name: String,
    /** 相对谱面音频目录的音源文件路径 */
    val file: String,
    /** 音源基准键位 0~87（默认 45，F#4） */
    val key: Int,
    /** 是否为可按下钢琴键的乐器（0/1） */
    val pressKey: Int
)
