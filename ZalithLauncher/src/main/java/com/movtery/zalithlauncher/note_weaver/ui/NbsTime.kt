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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.movtery.zalithlauncher.note_weaver.audio.buildTickTempos
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import kotlin.math.floor

/**
 * 将 tick 按 NoteBlockStudio 的 `time_str(tick / tempo)` 规则格式化为 `HH:MM:SS;mmm`；
 * 变速谱面使用该 tick 开始时的速度。
 */
@Composable
fun nbsTickTime(song: NbsSong, tick: Int): String {
    val tickTempos = remember(song) { buildTickTempos(song) }
    return remember(tickTempos, tick) { formatNbsTickTime(song, tickTempos, tick) }
}

internal fun formatNbsTickTime(song: NbsSong, tickTempos: FloatArray, tick: Int): String {
    val safeTick = tick.coerceIn(0, song.lengthTicks.coerceAtLeast(0))
    return formatNbsTime(safeTick / tickTempos[safeTick].toDouble())
}

/** NoteBlockStudio time_str：毫秒向下取整，小时数按 60 取模 */
internal fun formatNbsTime(seconds: Double): String {
    val wholeSeconds = floor(seconds).toLong()
    val hours = (wholeSeconds / 3600) % 60
    val minutes = (wholeSeconds / 60) % 60
    val secs = wholeSeconds % 60
    val millis = (floor(seconds * 1000).toLong() % 1000).toInt()
    return "${hours.twoDigits()}:${minutes.twoDigits()}:${secs.twoDigits()};${millis.threeDigits()}"
}

private fun Long.twoDigits(): String = toString().padStart(2, '0')

private fun Int.threeDigits(): String = toString().padStart(3, '0')
