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

package com.movtery.zalithlauncher.note_weaver

/** 播放器播放模式 */
enum class NoteWeaverPlaybackMode {
    /** 顺序播放 */
    SEQUENTIAL,
    /** 随机播放 */
    SHUFFLE,
    /** 单曲循环 */
    REPEAT_ONE,
    /** NBS 曲内循环 */
    SONG_LOOP;

    fun next(): NoteWeaverPlaybackMode = entries[(ordinal + 1) % entries.size]
}
