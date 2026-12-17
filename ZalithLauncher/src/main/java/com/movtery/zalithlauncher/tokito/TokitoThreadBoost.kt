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

package com.movtery.zalithlauncher.tokito

import android.os.Process
import com.movtery.zalithlauncher.game.launch.OptimizationProfile
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

private const val TAG = "TokitoThreadBoost"

/**
 * Plag Launcher: "light and fluid chunks", done with the priority of the threads of the game (no JVM argument).
 *
 * When a chunk loads, many worker threads of the game (the ones that build the chunks and generate the world) wake up at
 * the same time and take CPU time from the thread that draws the frames, so the FPS falls for a moment. Here the thread that
 * draws the game ("Render thread", "Client thread" in old versions) and the one of the single player world ("Server thread")
 * get a higher priority, and the workers get a slightly lower one. The workers are never sent to the background group of
 * Android (that would move them to the slow cores and the chunks would take forever): they only go a few steps behind.
 *
 * It is a hint to the scheduler of Android, not a promise: on a phone with free cores it changes little, and on a weak
 * phone the chunks may appear a little later. It runs while the game runs, only when the strong optimization or the switch
 * "Light and fluid chunks" is on, and it puts everything back when it is turned off.
 */
object TokitoThreadBoost {
    /** Priorities are `nice` values: the lower, the more CPU time. -8 is URGENT_DISPLAY and -4 is DISPLAY of Android. */
    private const val RENDER_PRIORITY = -8
    private const val SERVER_PRIORITY = -4

    /** A few steps behind (never 10 or more: that is the background group) */
    private const val WORKER_PRIORITY = 4
    private const val SCAN_EVERY_MS = 2000L

    /** The threads that were changed: thread id to the priority that was set (a thread that cannot be changed is kept here too, so it is not tried again) */
    private val changed = HashMap<Int, Int>()

    /** Looks for the threads of the game every two seconds (the workers are created while the game runs) */
    fun launchIn(scope: CoroutineScope): Job = scope.launch(Dispatchers.Default) {
        try {
            while (isActive) {
                if (OptimizationProfile.lightChunks()) scan() else restore()
                delay(SCAN_EVERY_MS)
            }
        } finally {
            restore()
        }
    }

    private fun priorityFor(name: String): Int? = when {
        name == "Render thread" || name == "Client thread" -> RENDER_PRIORITY
        name == "Server thread" -> SERVER_PRIORITY
        //workers of the game (names of the threads are cut at 15 characters by Linux)
        name.startsWith("Worker-Main") ||
            name.startsWith("Chunk Batcher") ||
            name.contains("Chunk Build", ignoreCase = true) ||
            name.contains("Chunk Render", ignoreCase = true) -> WORKER_PRIORITY
        else -> null
    }

    private fun scan() {
        val alive = HashSet<Int>()
        runCatching {
            File("/proc/self/task").listFiles()?.forEach { dir ->
                val tid = dir.name.toIntOrNull() ?: return@forEach
                alive.add(tid)
                val name = runCatching { File(dir, "comm").readText().trim() }.getOrDefault("")
                val wanted = priorityFor(name) ?: return@forEach
                if (changed[tid] == wanted) return@forEach
                changed[tid] = wanted
                try {
                    Process.setThreadPriority(tid, wanted)
                    Logger.info(TAG, "Thread \"$name\" ($tid): priority $wanted")
                } catch (e: Exception) {
                    //the system did not allow it: the thread stays as it was
                    Logger.warning(TAG, "Thread \"$name\" ($tid): priority $wanted was refused", e)
                }
            }
        }
        //a thread that ended must not stay in the list (its id can be used again by another thread)
        changed.keys.retainAll(alive)
    }

    /** Puts the threads that were changed back to the normal priority */
    fun restore() {
        if (changed.isEmpty()) return
        changed.keys.forEach { tid ->
            try {
                Process.setThreadPriority(tid, Process.THREAD_PRIORITY_DEFAULT)
            } catch (_: Exception) {
                //the thread ended
            }
        }
        changed.clear()
    }
}
