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

package com.movtery.zalithlauncher.note_weaver.ui

import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import kotlin.math.floor

/**
 * 将 tick 按 NoteBlockStudio 的 `time_str(tick / tempo)` 规则格式化为 `HH:MM:SS`；
 * 始终使用谱面基础速度，变速谱面（Tempo Changer）只影响播放推进，不影响 NBS 时间轴显示。
 */
fun nbsTickTime(song: NbsSong, tick: Int): String {
    val safeTick = tick.coerceIn(0, song.lengthTicks.coerceAtLeast(0))
    return formatNbsTime(safeTick / song.tempo.coerceAtLeast(0.25f).toDouble())
}

fun formatNbsTime(seconds: Double): String {
    val wholeSeconds = floor(seconds).toLong()
    val hours = (wholeSeconds / 3600) % 60
    val minutes = (wholeSeconds / 60) % 60
    val secs = wholeSeconds % 60
//    val millis = (floor(seconds * 1000).toLong() % 1000).toInt()
    return "${hours.twoDigits()}:${minutes.twoDigits()}:${secs.twoDigits()}"/* + ";${millis.threeDigits()}"*/
}

private fun Long.twoDigits(): String = toString().padStart(2, '0')

//private fun Int.threeDigits(): String = toString().padStart(3, '0')
