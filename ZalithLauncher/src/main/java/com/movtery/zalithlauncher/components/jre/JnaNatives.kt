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

package com.movtery.zalithlauncher.components.jre

import java.io.File

internal fun resolveJnaNativeVersion(libraryVersion: String): String =
    // FIXME: Mojang 暂时只对 Windows 平台的库打补丁，其余库暂不影响，后续可能变更命名方式或库不兼容
    libraryVersion.removeSuffix("-mojang")

internal fun findJnaNativeDir(rootDir: File, libraryVersion: String): File? {
    val directory = File(rootDir, resolveJnaNativeVersion(libraryVersion))
    val library = File(directory, "libjnidispatch.so")
    return directory.takeIf { library.isFile && library.length() > 0L }
}
