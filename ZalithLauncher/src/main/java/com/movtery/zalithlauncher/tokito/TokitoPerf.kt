/*
 * Tokito Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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

import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.game.launch.DeviceProfile
import com.movtery.zalithlauncher.game.launch.MCOptions
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.utils.isLowerVer
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import kotlin.math.roundToInt

private const val TAG = "TokitoPerf"

/**
 * Plag Launcher: the logic of the Performance category (the options of the "Starling" style list).
 *
 * Everything that is here has a real effect, and it is applied in one of two moments:
 * - **while the game runs:** the critical-heat safety brake, background power behavior, requested display refresh
 *   rate and touch dispatch (see `VMActivity` and `FpsGovernor`);
 * - **when the game starts:** vertical sync and the Super Performance Mode (they are written in the options of the
 *   game and in the environment of the process, see `GameHandler` and `Launcher`).
 *
 * The three "modes" of the Experimental list work on top of the others:
 * - **Battery:** 60 FPS, vertical sync on, screen at 60 Hz.
 * - **Max FPS:** no ceiling, vertical sync off, the highest refresh rate that the phone may ask for.
 * - **Super Performance:** the video options of the game that cost the most go to the lightest value.
 */
object TokitoPerf {
    /** Highest refresh rate of the list on a phone that is not old (the Display refresh rate setting) */
    const val MAX_HZ_NEW_PHONE = 165

    /** A phone from 2020 or before (see [DeviceProfile.isOldPhone]) goes up to 120 Hz */
    const val MAX_HZ_OLD_PHONE = 120

    /** FPS of the Battery mode */
    const val BATTERY_FPS = 60

    // ------------------------------------------------------------------------------ Lighter launcher

    /** The Twitch or YouTube account of the player says that the live is on (read by the Live accounts screen) */
    var detectedLive by mutableStateOf(false)

    /**
     * A short lag was seen a moment ago ([PlagFluid]): the animations that move on their own (the flowing colors of the
     * borders, the hue of the theme) are held still for under a second, and then they go on from where they stopped.
     * Nothing else changes (the moving background, the blur and the flames stay as they are). It is a state read,
     * so the animations that read it inside their draw scopes change by themselves.
     */
    fun lightUi(): Boolean = launching || introPlaying || PlagFluid.level >= 1

    /**
     * true while the game is being opened: the launch screen covers the launcher, so what moves under it
     * (the flowing colors, the hero, the background video) is held still and the phone's effort goes to the game
     */
    var launching by mutableStateOf(false)

    /** true while the opening video plays over the launcher (the launcher under it holds its moving colors still) */
    var introPlaying by mutableStateOf(false)

    /**
     * The moving background is only stopped while the game is being opened (the launch screen covers it);
     * it comes back by itself when the launch ends. It is never stopped by the adaptive launcher.
     */
    fun pauseVideo(): Boolean = launching

    private const val SUPER_BACKUP = "tokito_super_backup.txt"
    private const val ABSENT = "~absent~"

    /** Kept for reading old preferences and source compatibility; the manual limiter is not exposed or applied. */
    val ceilingChoices: List<Int> = listOf(0, 30, 45, 60, 90, 120, 144, 165, 240, 260)

    /** The highest refresh rate that the list offers on this phone */
    fun maxSelectableHz(): Int = if (DeviceProfile.isOldPhone) MAX_HZ_OLD_PHONE else MAX_HZ_NEW_PHONE

    /** The refresh rates of the list: 0 (the launcher chooses) and the usual rates up to [maxSelectableHz] */
    fun hzChoices(): List<Int> {
        val max = maxSelectableHz()
        return listOf(0, 60, 90, 120, 144, 165).filter { it == 0 || it <= max }
    }

    /** The refresh rates that the screen really has (the others of the list are only a request) */
    fun supportedRates(context: Context): Set<Int> {
        val display = context.getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            ?: return emptySet()
        return runCatching {
            display.supportedModes.map { it.refreshRate.roundToInt() }.toSet()
        }.getOrDefault(emptySet())
    }

    fun batteryOn(): Boolean = AllSettings.perfBatteryMode.getValue()

    fun maxFpsOn(): Boolean = AllSettings.perfMaxFpsMode.getValue()

    /** The Battery and the Max FPS modes exclude each other */
    fun setBatteryMode(on: Boolean) {
        AllSettings.perfBatteryMode.save(on)
        if (on) AllSettings.perfMaxFpsMode.save(false)
    }

    fun setMaxFpsMode(on: Boolean) {
        AllSettings.perfMaxFpsMode.save(on)
        if (on) AllSettings.perfBatteryMode.save(false)
    }

    /**
     * Plag Launcher: the manual FPS ceiling was removed because it could interfere with the device's
     * own frame pacing. Keep the stored setting for backward compatibility, but never apply it.
     * Battery mode and the critical-temperature safety brake remain separate, explicit protections.
     */
    fun effectiveCeiling(): Int = 0

    /** Vertical sync that is really used */
    fun effectiveVsync(): Boolean = when {
        maxFpsOn() -> false
        batteryOn() -> true
        else -> AllSettings.perfVsync.getValue()
    }

    /** The refresh rate that the screen is asked for (0 = the launcher decides) */
    fun effectiveHz(): Int = when {
        maxFpsOn() -> maxSelectableHz()
        batteryOn() -> BATTERY_FPS
        else -> AllSettings.perfDisplayHz.getValue().coerceAtMost(maxSelectableHz())
    }

    /** Touch dispatch without grouping the events with the frames of the screen */
    fun zeroLatencyTouch(): Boolean = AllSettings.perfZeroLatencyTouch.getValue()

    /** The environment of the game process */
    fun applyEnv(envMap: MutableMap<String, String>) {
        //without this variable the swap interval of the Zink path stays at 0 (see egl_bridge.c)
        if (effectiveVsync()) envMap["POJAV_VSYNC_IN_ZINK"] = "1"
    }

    /**
     * The options of the game that this category changes. Called before [MCOptions.save] when the game starts.
     * It never throws: a failure here must not stop the game from opening.
     */
    fun applyGameOptions(version: Version) {
        runCatching { applyVsyncOption() }
            .onFailure { Logger.warning(TAG, "Could not write the vertical sync option", it) }
        runCatching { applyClouds(version) }
            .onFailure { Logger.warning(TAG, "Could not write the cloud option", it) }
        runCatching { applyRenderDistance() }
            .onFailure { Logger.warning(TAG, "Could not write the render distance", it) }
        runCatching { applySuperMode(version) }
            .onFailure { Logger.warning(TAG, "Could not apply the Super Performance Mode", it) }
    }

    private fun applyVsyncOption() {
        if (effectiveVsync()) {
            MCOptions.set("enableVsync", "true")
            AllSettings.perfVsyncApplied.save(true)
        } else if (AllSettings.perfVsyncApplied.getValue()) {
            //the launcher turned it on at the last start: put it back
            MCOptions.set("enableVsync", "false")
            AllSettings.perfVsyncApplied.save(false)
        }
    }

    /** Render distance in chunks (0 = the game decides). The same key is used by every version of the game. */
    private fun applyRenderDistance() {
        val chunks = AllSettings.perfRenderDistance.getValue()
        if (chunks <= 0) return
        MCOptions.set("renderDistance", chunks.coerceIn(2, 32).toString())
    }

    /** Cloud rendering: 0 = the game decides, 1 = off, 2 = fast, 3 = fancy */
    private fun applyClouds(version: Version) {
        val choice = AllSettings.perfClouds.getValue()
        if (choice == 0) return
        val mc = version.getVersionInfo()?.minecraftVersion.orEmpty()
        val veryOld = mc.isNotEmpty() && mc.isLowerVer("1.9")
        val oldFormat = mc.isNotEmpty() && mc.isLowerVer("1.16")
        if (veryOld) {
            MCOptions.set("clouds", if (choice == 1) "false" else "true")
        } else {
            val word = when (choice) {
                1 -> "false"
                2 -> "fast"
                else -> "true"
            }
            MCOptions.set("renderClouds", if (oldFormat) word else "\"$word\"")
        }
    }

    // ------------------------------------------------------------------------------------ Super Performance Mode

    /** The lightest value of the video options that cost the most. Unknown keys are ignored by the game. */
    private fun superValues(version: Version): Map<String, String> {
        val mc = version.getVersionInfo()?.minecraftVersion.orEmpty()
        val oldFormat = mc.isNotEmpty() && mc.isLowerVer("1.16")
        val veryOld = mc.isNotEmpty() && mc.isLowerVer("1.9")
        return buildMap {
            put("particles", "2")
            put("fancyGraphics", "false")
            put("graphicsMode", "0")
            put("entityShadows", "false")
            put("ao", if (oldFormat) "0" else "false")
            put("biomeBlendRadius", "0")
            put("mipmapLevels", "0")
            when {
                veryOld -> put("clouds", "false")
                oldFormat -> put("renderClouds", "false")
                else -> put("renderClouds", "\"false\"")
            }
        }
    }

    private fun applySuperMode(version: Version) {
        val gameDir = runCatching { version.getGameDir() }.getOrNull() ?: return
        val backupFile = File(gameDir, SUPER_BACKUP)
        val saved = readBackup(backupFile)

        if (AllSettings.perfSuperMode.getValue()) {
            val result = linkedMapOf<String, Pair<String, String>>()
            superValues(version).forEach { (key, applied) ->
                val current = MCOptions.get(key)
                val original = saved[key]?.first ?: current ?: ABSENT
                if (current != applied) MCOptions.set(key, applied)
                result[key] = original to applied
            }
            writeBackup(backupFile, result)
        } else if (saved.isNotEmpty()) {
            saved.forEach { (key, pair) ->
                val (original, applied) = pair
                //an option that the player changed in the game after that is left as the player chose
                if (MCOptions.get(key) != applied) return@forEach
                if (original == ABSENT) MCOptions.remove(key) else MCOptions.set(key, original)
            }
            backupFile.delete()
        }
    }

    private fun readBackup(file: File): Map<String, Pair<String, String>> {
        if (!file.exists()) return emptyMap()
        return runCatching {
            file.readLines().mapNotNull { line ->
                val parts = line.split('\t', limit = 3)
                if (parts.size == 3) parts[0] to (parts[1] to parts[2]) else null
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    private fun writeBackup(file: File, values: Map<String, Pair<String, String>>) {
        runCatching {
            file.writeText(values.entries.joinToString("\n") { (key, pair) -> "$key\t${pair.first}\t${pair.second}" })
        }.onFailure { Logger.warning(TAG, "Could not write the backup of the Super Performance Mode", it) }
    }
}
