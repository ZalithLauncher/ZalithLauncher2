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

package com.movtery.zalithlauncher.setting.enums

import com.movtery.zalithlauncher.R

/**
 * Plag Launcher: the optimization of the launcher and of the phone (frame limiter, refresh rate, heat, shader cache,
 * JVM). It never changes the options inside the game (`options.txt`). What it does is in `OptimizationProfile` and
 * `FpsGovernor`.
 *
 * The menus of the old modes (Live, PVP, Brutal and Survival) are gone: the launcher has one strong optimization that
 * is on by default ([BRUTAL] is the profile that it uses, shown as "Otimização forte") and a switch on the
 * Performance page that turns it off ([OFF]). The other entries stay only so that old saved settings can be read;
 * the launcher moves them to [BRUTAL] the first time r0.0.2 starts (see `SettingsInitializer`).
 *
 * - [OFF]: nothing is changed.
 * - [BRUTAL] (the strong optimization): nothing locks the FPS (no limit, the screen at its highest refresh rate, only
 *   a safety brake when the phone is critically hot); sustained performance; bigger shader cache; light and fluid
 *   chunks (priority of the threads of the game); and the game drops to a low FPS while it is in the background.
 * - [PVP], [SURVIVAL] and [LIVE]: old modes, kept only for old settings.
 *
 * @param labelRes full name of the mode
 * @param chipRes short name
 * @param descRes what the mode does
 */
enum class OptimizationMode(
    val labelRes: Int,
    val chipRes: Int,
    val descRes: Int
) {
    OFF(R.string.tokito_opt_off, R.string.tokito_opt_chip_off, R.string.tokito_opt_off_desc),
    PVP(R.string.tokito_opt_pvp, R.string.tokito_opt_chip_pvp, R.string.tokito_opt_pvp_desc),
    SURVIVAL(R.string.tokito_opt_survival, R.string.tokito_opt_chip_survival, R.string.tokito_opt_survival_desc),
    BRUTAL(R.string.tokito_opt_brutal, R.string.tokito_opt_chip_brutal, R.string.tokito_opt_brutal_desc),
    LIVE(R.string.tokito_opt_live, R.string.tokito_opt_chip_live, R.string.tokito_opt_live_desc);

    /** The FPS governor (no lock, only the safety brake for heat and the background) runs while the game is open */
    val limitsFps: Boolean get() = this != OFF

    /** Highest FPS of the governor: Survival is calmer (90) and Live stays where the video encoder of the phone follows (60) */
    val fpsCeilingCap: Int
        get() = when (this) {
            SURVIVAL -> 90
            LIVE -> 60
            else -> Int.MAX_VALUE
        }

    /** Sustained performance mode while the game runs */
    val keepsSteadyClock: Boolean get() = this != OFF

    /** Bigger shader cache for the Mesa based renderers */
    val growsShaderCache: Boolean get() = this == SURVIVAL || this == BRUTAL || this == LIVE

    /** Light and fluid chunks: priority of the threads of the game, so a chunk that loads takes less from the FPS */
    val includesLightChunks: Boolean get() = this == BRUTAL || this == LIVE

    /** While the game is in the background the limit drops to 10 FPS (less heat and battery) and comes back when it returns */
    val quietBackground: Boolean get() = this == SURVIVAL || this == BRUTAL

    /** Whether the mode is on */
    val isActive: Boolean get() = this != OFF
}
