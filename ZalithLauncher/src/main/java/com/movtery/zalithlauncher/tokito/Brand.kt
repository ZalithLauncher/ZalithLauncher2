/*
 * Tokito Launcher
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com>, the Tokito Launcher creators and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.tokito

import com.movtery.zalithlauncher.BuildConfig

/**
 * Plag Launcher: which brand this build is. The same code builds three apps that install side by side:
 * Tokito Launcher (stable), Tokito Preview (test channel) and Plag Launcher (the union of both, with its own name,
 * icon, black / white / gray liquid glass look, video background and the Nucleo).
 *
 * The brand comes from `launcher_brand` in `gradle.properties` (BuildConfig.BRAND).
 */
object Brand {
    /** "plag" or "tokito" */
    val id: String = BuildConfig.BRAND

    /** This build is Plag Launcher */
    val isPlag: Boolean = id == "plag"

    /** This build is the Tokito Preview test channel */
    val isPreview: Boolean = !isPlag && BuildConfig.APPLICATION_ID.removeSuffix(".debug").endsWith(".preview")

    /** Name of the branch that holds the `tokito-update.json` announcements of this app */
    val updateBranch: String = when {
        isPlag -> "plag"
        isPreview -> "preview"
        else -> "main"
    }

    /**
     * The version as people read it. The technical name has a hyphen and never a space ("r0.1.2-OverFix"), because it also
     * goes to the arguments of the JVM and to the name of the APK; here the hyphen becomes a space ("r0.1.2 OverFix").
     * "r0.0.1" stays as it is; a numeric version name gets a "v" ("0.11.5" becomes "v0.11.5").
     */
    val versionLabel: String = BuildConfig.VERSION_NAME.replace('-', ' ')
        .let { if (it.firstOrNull()?.isDigit() == true) "v$it" else it }

    /** The name that people see (the app name of the launcher, in the language independent places) */
    val displayName: String = when {
        isPlag -> "Plag Launcher"
        isPreview -> "Tokito Preview"
        else -> "Tokito Launcher"
    }
}
