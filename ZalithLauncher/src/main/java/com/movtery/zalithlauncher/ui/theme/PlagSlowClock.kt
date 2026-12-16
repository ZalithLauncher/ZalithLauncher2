/*
 * Plag Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Plag Launcher contributors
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

package com.movtery.zalithlauncher.ui.theme

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/*
 * Plag Launcher: the slow clock.
 *
 * Everything that moves by itself on the launcher (the gradient of the Plag Colors, the lines of the floor of the home,
 * the pulse of the festival title, the skeletons that wait for a list, the bars of the equalizer) used to ask for a new
 * frame 60 times a second (an infinite animation each). Now they all read this one clock, which ticks only a few times
 * a second and stops by itself while the launcher is not on the screen. The decorations are very slow, so nobody sees
 * the steps, but the work (and the heat, and the lag of the menus) is a small part of what it was.
 */

/** How long the slow clock waits between two ticks (ms) */
const val PLAG_CLOCK_STEP_MS = 125L

/** A clock that never moves: what the decorations read where there is no theme to provide the real one */
private val StillClock: State<Long> = mutableLongStateOf(0L)

/** The clock of the decorations: the time (ms) of its last tick. The theme provides it. */
val LocalPlagClock = staticCompositionLocalOf<State<Long>> { StillClock }

/**
 * Creates the slow clock. Only the theme needs to call it (one for the whole launcher). It ticks while the screen is on
 * (the state of the activity is "resumed") and sleeps otherwise.
 */
@Composable
fun rememberPlagClock(): State<Long> {
    val owner = LocalLifecycleOwner.current
    val clock = remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                clock.longValue = SystemClock.uptimeMillis()
                delay(PLAG_CLOCK_STEP_MS)
            }
        }
    }
    return clock
}

/** Where a loop of [periodMs] is now, from 0 to 1 (and back to 0). Read it inside a draw scope or a graphics layer. */
fun State<Long>.loop(periodMs: Int): Float = (value % periodMs).toFloat() / periodMs

/** The same loop, but going and coming back: 0, up to 1 in the middle of the period, and down to 0 */
fun State<Long>.pingPong(periodMs: Int): Float {
    val t = loop(periodMs)
    return if (t < 0.5f) t * 2f else (1f - t) * 2f
}
