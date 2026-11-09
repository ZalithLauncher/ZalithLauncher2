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
import androidx.compose.ui.res.stringResource
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import java.io.File

@Composable
fun noteWeaverSongTitle(song: NbsSong, file: File?): String =
    song.title.ifBlank { file?.nameWithoutExtension ?: stringResource(R.string.note_weaver_unknown_song) }

@Composable
fun noteWeaverMetadata(value: String?): String =
    value?.takeIf { it.isNotBlank() } ?: stringResource(R.string.note_weaver_not_provided)

@Composable
fun noteWeaverAuthor(song: NbsSong): String =
    song.author?.takeIf { it.isNotBlank() } ?: stringResource(R.string.note_weaver_unknown_artist)

fun noteWeaverLibraryDuration(song: NbsSong): String {
    val tempo = song.tempo.coerceAtLeast(0.25f)
    return formatNbsTime(song.lengthTicks / tempo.toDouble())
}
