/*
 * Tokito Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Tokito Launcher contributors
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

package com.movtery.zalithlauncher.game.launch

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.bridge.ZLBridge
import com.movtery.zalithlauncher.setting.enums.OptimizationMode
import com.movtery.zalithlauncher.tokito.TokitoPerf
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.lwjgl.glfw.CallbackBridge

private const val TAG = "FpsGovernor"

/**
 * Tokito Launcher: what the FPS governor is doing now (read by the game menu).
 */
object FpsGovernorState {
    /** FPS limit in use (0 = no limit) */
    var targetFps by mutableIntStateOf(0)

    /** FPS the game really draws */
    var currentFps by mutableIntStateOf(0)

    /** Refresh rate of the screen, in Hz */
    var displayHz by mutableIntStateOf(0)

    /** Heat of the phone: 0 = cool ... 4 = critical */
    var heat by mutableIntStateOf(0)

    /** An old phone (2020 or before) that is very hot: the player is warned */
    var danger by mutableStateOf(false)

    fun reset() {
        targetFps = 0
        currentFps = 0
        heat = 0
        danger = false
    }
}

/**
 * Plag Launcher: what the strong optimization does with the FPS while the game runs. It runs in the game process.
 *
 * **Nothing locks the FPS.** The old governor (a limit that moved in steps of 10 with the heat and with what the phone
 * held, the "adaptive" even rates like 60 on a 120 Hz screen, the calibration) is gone: it kept the FPS at a value, and
 * the player wants the most FPS that the phone can do.
 *
 * - **No limit:** the native frame limiter ([ZLBridge.setFpsLimit]) is only set when the player chose a ceiling in the
 *   Performance category (see [TokitoPerf.effectiveCeiling]; the Battery mode is 60 and the Max FPS mode has none).
 *   Otherwise it is 0 (no limit).
 * - **Screen:** it stays at its highest refresh rate (see `VMActivity.applyMaxRefreshRatePolicy`).
 * - **Safety brake:** the one thing that can still hold the FPS down. When the phone gets to a critical temperature
 *   (the battery at 50 degrees or more, or Android saying the thermal state is critical) the limit goes to 60 FPS, and it
 *   goes away again when the phone is back to warm or cooler ([RELEASE_HEAT]). An old phone (2020 or before) that is
 *   very hot is also warned ([FpsGovernorState.danger]).
 * - **Background:** in the optimization that is on, when the game goes to the background the limit goes to 10 FPS
 *   (less heat and battery) and comes back when it returns.
 *
 * Nothing is written in the options of the game.
 *
 * @param applyRefresh asks the activity to apply the refresh rate policy again (the screen stays at its highest rate)
 * @param currentDisplayHz reads the refresh rate that the screen has now
 */
class FpsGovernor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val currentDisplayHz: () -> Int,
    private val applyRefresh: (fps: Int) -> Unit,
    private val onDanger: () -> Unit = {}
) {
    private var job: Job? = null
    private var mode = OptimizationMode.OFF

    /** The only limit that is not a safety one: what the player chose (0 = none) */
    private var ceiling = 0

    /** The limit that is in the native limiter now (0 = none) */
    private var limit = 0
    private var braking = false
    private var lastDangerWarning = 0L

    @Volatile
    private var inBackground = false

    fun start() {
        if (job?.isActive == true) return
        mode = OptimizationProfile.currentMode()
        ceiling = computeCeiling()
        braking = false
        if (!mode.limitsFps) {
            //the strong optimization is off: only what the player chose in the Performance category
            ZLBridge.setFpsLimit(ceiling)
            FpsGovernorState.reset()
            return
        }
        apply(ceiling)
        Logger.info(TAG, "Strong optimization started, no FPS lock (ceiling=${if (ceiling > 0) ceiling else "none"})")

        job = scope.launch {
            while (isActive) {
                delay(1000L)
                runCatching { tick() }.onFailure { Logger.warning(TAG, "Governor tick failed", it) }
            }
        }
    }

    /** The optimization or an option of the Performance category was changed while the game runs: start again */
    fun restart() {
        stop()
        start()
    }

    fun stop() {
        job?.cancel()
        job = null
        ZLBridge.setFpsLimit(0)
        FpsGovernorState.reset()
    }

    /** The game went to the background (true) or came back (false) */
    fun setBackground(background: Boolean) {
        if (job?.isActive != true) return
        inBackground = background
        if (!mode.quietBackground) return
        if (background) {
            ZLBridge.setFpsLimit(BACKGROUND_FPS)
            FpsGovernorState.targetFps = BACKGROUND_FPS
        } else {
            apply(limit)
        }
    }

    /** The limit that the player asked for (0 = none). An old mode that caps the FPS (Live) still does it. */
    private fun computeCeiling(): Int {
        val manual = TokitoPerf.effectiveCeiling()
        val byMode = mode.fpsCeilingCap
        return when {
            byMode == Int.MAX_VALUE -> manual
            manual > 0 -> minOf(manual, byMode)
            else -> byMode
        }
    }

    /** The limit of the safety brake: 60 FPS, or the ceiling of the player when it is lower */
    private fun brakeLimit(): Int = if (ceiling in 1 until BRAKE_FPS) ceiling else BRAKE_FPS

    /** An old phone that is very hot: warn the player (at most once in a while) */
    private fun updateDanger(heat: Int, now: Long) {
        val danger = DeviceProfile.isOldPhone && heat >= 3
        if (danger != FpsGovernorState.danger) FpsGovernorState.danger = danger
        if (danger && now - lastDangerWarning > DANGER_WARNING_GAP_MS) {
            lastDangerWarning = now
            onDanger()
        }
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val heat = readHeat()
        FpsGovernorState.heat = heat
        FpsGovernorState.currentFps = CallbackBridge.getCurrentFps()
        FpsGovernorState.displayHz = currentDisplayHz()
        updateDanger(heat, now)
        if (inBackground) return

        //the safety brake is the only thing that moves the limit
        if (!braking && heat >= BRAKE_HEAT) {
            braking = true
            apply(brakeLimit())
            Logger.warning(TAG, "Critical heat: the limit is $limit FPS until the phone cools down")
        } else if (braking && heat <= RELEASE_HEAT) {
            braking = false
            apply(ceiling)
            Logger.info(TAG, "The phone cooled down: the limit is back to " + if (ceiling > 0) "$ceiling FPS" else "none")
        }
    }

    private fun apply(fps: Int) {
        limit = fps
        if (inBackground && mode.quietBackground) return
        ZLBridge.setFpsLimit(fps)
        FpsGovernorState.targetFps = fps
        applyRefresh(fps)
    }

    /**
     * Heat of the phone from 0 (cool) to 4 (critical): the thermal state that Android reports (Android 10+) or
     * the temperature of the battery, whichever is higher.
     */
    private fun readHeat(): Int {
        var heat = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val status = context.getSystemService(PowerManager::class.java)?.currentThermalStatus ?: 0
            heat = when {
                status <= PowerManager.THERMAL_STATUS_NONE -> 0
                status == PowerManager.THERMAL_STATUS_LIGHT -> 1
                status == PowerManager.THERMAL_STATUS_MODERATE -> 2
                status == PowerManager.THERMAL_STATUS_SEVERE -> 3
                else -> 4
            }
        }
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val byBattery = when {
            tenths >= 500 -> 4
            tenths >= 470 -> 3
            tenths >= 440 -> 2
            tenths >= 410 -> 1
            else -> 0
        }
        return maxOf(heat, byBattery)
    }

    companion object {
        private const val BACKGROUND_FPS = 10

        /** The safety brake: 60 FPS while the heat is [BRAKE_HEAT] or more, until it falls to [RELEASE_HEAT] */
        private const val BRAKE_FPS = 60
        private const val BRAKE_HEAT = 4
        private const val RELEASE_HEAT = 2
        private const val DANGER_WARNING_GAP_MS = 3 * 60_000L
    }
}
