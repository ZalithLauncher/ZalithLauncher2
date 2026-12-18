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

package com.movtery.zalithlauncher.setting

import android.content.Context
import com.movtery.zalithlauncher.setting.enums.BackgroundBlur
import com.movtery.zalithlauncher.setting.enums.OptimizationMode
import com.movtery.zalithlauncher.ui.theme.LauncherStyle
import com.movtery.zalithlauncher.utils.device.Architecture
import com.movtery.zalithlauncher.utils.platform.bytesToMB
import com.movtery.zalithlauncher.utils.platform.getTotalMemory
import com.movtery.zalithlauncher.utils.string.splitPreservingQuotes
import com.movtery.zalithlauncher.tokito.LiveAccounts
import com.movtery.zalithlauncher.tokito.TokitoStream

private const val LWJGL_LIB_NAME_ARG = "-Dorg.lwjgl.opengl.libname="

/**
 * 初始化处理所有设置项
 * @param reloadAll 是否重新加载全部设置项
 */
fun loadAllSettings(context: Context, reloadAll: Boolean = false) {
    if (reloadAll) AllSettings.reloadAll()
    if (AllSettings.ramAllocation.getValue() == null) {
        val ram = findBestRAMAllocation(context)
        AllSettings.ramAllocation.save(ram)
    }
    val jvmArgs = AllSettings.jvmArgs.getValue()
    jvmArgs.splitPreservingQuotes().find { it.startsWith(LWJGL_LIB_NAME_ARG) }?.let { arg ->
        AllSettings.jvmArgs.save(jvmArgs.replace(arg, ""))
    }
    migrateTokitoPvpSwitch()
    migrateRemovedLauncherStyles()
    migrateStrongOptimization()
    enforceLiveLogin()
}

/**
 * Plag Launcher r0.1.7: the styles Tokito and Zalith are gone and Transparent is the default style. Whoever still had
 * one of the two saved goes to Transparent, with the translucency of that style. A wallpaper that the player picked
 * is never touched. Runs once: after it the saved style is a valid one.
 */
private fun migrateRemovedLauncherStyles() {
    val saved = launcherMMKV().getString("launcherStyle", null)
    if (saved == "TOKITO" || saved == "ZALITH") {
        AllSettings.launcherStyle.save(LauncherStyle.TRANSPARENT)
        AllSettings.launcherBackgroundOpacity.save(25)
        AllSettings.backgroundBlur.save(0)
        AllSettings.backgroundBlurType.save(BackgroundBlur.Background)
    }
}

/**
 * Plag Launcher r0.0.2: the modes Live, PVP, Brutal and Survival are gone, there is one strong optimization that is on
 * by default. Everyone gets it turned on once (also whoever had one of the old modes); after that the switch of the
 * Performance page is the choice of the player.
 */
private fun migrateStrongOptimization() {
    if (!AllSettings.plagStrongOptimizationSet.getValue()) {
        AllSettings.launcherOptimizationMode.save(OptimizationMode.BRUTAL)
        AllSettings.plagStrongOptimizationSet.save(true)
    }
}

/**
 * Plag Launcher: the Live mode needs a linked account. Whoever had the Live mode on from an older version, without
 * an account, goes back to the mode used before.
 */
private fun enforceLiveLogin() {
    if (AllSettings.launcherOptimizationMode.getValue() == OptimizationMode.LIVE && !LiveAccounts.canGoLive()) {
        TokitoStream.setLive(false)
    }
}

/**
 * Tokito Launcher 0.11.4: the PVP on/off switch of 0.11.3 became the optimization mode selector.
 * Whoever had the PVP mode on keeps it on, only once.
 */
private fun migrateTokitoPvpSwitch() {
    if (AllSettings.launcherPvpMode.getValue()) {
        if (AllSettings.launcherOptimizationMode.getValue() == OptimizationMode.OFF) {
            AllSettings.launcherOptimizationMode.save(OptimizationMode.PVP)
        }
        AllSettings.launcherPvpMode.save(false)
    }
}

/**
 * This functions aims at finding the best default RAM amount,
 * according to the RAM amount of the physical device.
 * Put not enough RAM ? Minecraft will lag and crash.
 * Put too much RAM ?
 * The GC will lag, android won't be able to breathe properly.
 * [Modified from PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher/blob/5de6822/app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/prefs/LauncherPreferences.java#L142-L154)
 * @param context Context needed to get the total memory of the device.
 * @return The best default value found.
 */
fun findBestRAMAllocation(context: Context): Int {
    if (Architecture.is32BitsDevice) return 696

    val deviceRam = getTotalMemory(context).bytesToMB()
    return when {
        deviceRam < 1024 -> 296
        deviceRam < 1536 -> 448
        deviceRam < 2048 -> 656
        deviceRam < 3064 -> 936
        deviceRam < 4096 -> 1144
        deviceRam < 6144 -> 1536
        else -> 2048 //Default RAM allocation for 64 bits
    }
}