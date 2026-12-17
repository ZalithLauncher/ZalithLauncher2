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

import android.app.Activity
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.game.launch.DisplayRates
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "PlagFluid"

/**
 * Plag Launcher: the launcher is fluid and adapts to the phone.
 *
 * - **Refresh rate:** the launcher independently asks Android for the highest refresh rate available at the current
 *   resolution. The game's refresh-rate policy remains controlled by its own setting.
 * - **Short-lag relief:** the window tells how long every frame took ([FrameMetrics]). When a few frames in a row are
 *   slower than the refresh rate allows (a short lag: a screen that opens, a list that loads, an image that is
 *   decoded), the animations that move on their own (the flowing colors of the borders and the hue of the theme) are
 *   held still for a moment ([RELIEF_MS]), so the phone can finish the heavy frames, and then they go on from where they
 *   stopped. **Nothing is turned off:** the moving background, the blur, the flames, the intro and every other animation
 *   stay as they are. After a relief there is a pause ([COOLDOWN_MS]) before the next one, so the animations are held
 *   still for a third of the time at most, even on a phone that is always slow.
 *
 * The animations read [level] through `TokitoPerf.lightUi()` inside their draw scopes, which is a state read, so
 * nothing needs to be told when it changes. The switch "Adaptive launcher" (`plagAdaptiveUi`) turns the relief off; the
 * refresh rate part is always applied.
 */
object PlagFluid {
    /** 0 = everything moves, 1 = a short lag was seen and the animations that move on their own are still for a moment */
    var level by mutableIntStateOf(0)
        private set

    /** How many of the last frames are looked at, and how many of them must be slow to call it a lag */
    private const val RECENT_FRAMES = 10
    private const val SLOW_IN_RECENT = 3

    /** A frame is slow above 1.5 times the time that the refresh rate allows, and a hitch above 4 times (and 50 ms) */
    private const val SLOW_FACTOR = 1.5
    private const val HITCH_FACTOR = 4.0
    private const val HITCH_MIN_NS = 50_000_000L

    private const val RELIEF_MS = 700L
    private const val COOLDOWN_MS = 1500L
    private const val STARTUP_GRACE_MS = 4000L

    private var listener: Window.OnFrameMetricsAvailableListener? = null
    private var listenerWindow: Window? = null
    private var display: Display? = null
    private var attachedAt = 0L

    /** One bit for each of the last frames: 1 = slow */
    private var recent = 0
    private var cooldownUntil = 0L

    private val handler = Handler(Looper.getMainLooper())
    private val endRelief = Runnable {
        level = 0
        recent = 0
        cooldownUntil = SystemClock.elapsedRealtime() + COOLDOWN_MS
    }

    /** Highest refresh rate request for the launcher window, independent of the game's FPS/Hz settings. */
    fun applyMaxHz(activity: Activity) {
        runCatching {
            val shown = displayOf(activity) ?: return
            val best = DisplayRates.sameResolutionModes(shown)
                .maxByOrNull { mode -> mode.refreshRate } ?: return
            val window = activity.window
            val attributes = window.attributes
            val targetRate = best.refreshRate
            if (
                attributes.preferredDisplayModeId != best.modeId ||
                attributes.preferredRefreshRate != targetRate
            ) {
                attributes.preferredDisplayModeId = best.modeId
                // Also state the rate explicitly; Android may otherwise retain a previous app's preferred rate.
                attributes.preferredRefreshRate = targetRate
                window.attributes = attributes
            }
        }.onFailure { Logger.warning(TAG, "Could not ask for the device's highest refresh rate", it) }
    }

    /** Starts to watch the frames of this window (the activity of the launcher) and asks for the highest refresh rate */
    fun attach(activity: Activity) {
        applyMaxHz(activity)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        detach()
        runCatching {
            val window = activity.window
            display = displayOf(activity)
            attachedAt = SystemClock.elapsedRealtime()
            recent = 0
            cooldownUntil = 0L
            val frameListener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
                val first = metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L
                onFrame(metrics.getMetric(FrameMetrics.TOTAL_DURATION), first)
            }
            window.addOnFrameMetricsAvailableListener(frameListener, handler)
            listener = frameListener
            listenerWindow = window
        }.onFailure { Logger.warning(TAG, "Could not watch the frames", it) }
    }

    fun detach() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val frameListener = listener
            val window = listenerWindow
            if (frameListener != null && window != null) {
                runCatching { window.removeOnFrameMetricsAvailableListener(frameListener) }
            }
        }
        handler.removeCallbacks(endRelief)
        listener = null
        listenerWindow = null
        display = null
        level = 0
    }

    private fun displayOf(activity: Activity): Display? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                activity.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            }
        }.getOrNull()
    }

    private fun onFrame(totalNs: Long, first: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!AllSettings.plagAdaptiveUi.getValue()) {
            if (level != 0) {
                handler.removeCallbacks(endRelief)
                level = 0
            }
            recent = 0
            return
        }
        //the first frames of a screen that opens are always slow and say nothing about the phone
        if (first || now - attachedAt < STARTUP_GRACE_MS) return

        val hz = display?.refreshRate?.takeIf { it >= 30f } ?: 60f
        val budgetNs = 1_000_000_000.0 / hz
        val slow = totalNs > budgetNs * SLOW_FACTOR
        val hitch = totalNs > budgetNs * HITCH_FACTOR && totalNs > HITCH_MIN_NS
        recent = ((recent shl 1) or (if (slow) 1 else 0)) and ((1 shl RECENT_FRAMES) - 1)

        if (level == 0 && now >= cooldownUntil && (hitch || Integer.bitCount(recent) >= SLOW_IN_RECENT)) {
            level = 1
            handler.postDelayed(endRelief, RELIEF_MS)
        }
    }
}
