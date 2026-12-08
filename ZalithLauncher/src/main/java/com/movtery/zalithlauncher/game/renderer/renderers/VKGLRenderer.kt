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

package com.movtery.zalithlauncher.game.renderer.renderers

import com.movtery.zalithlauncher.game.renderer.RendererInterface

object VKGLRenderer : RendererInterface {
    override fun getRendererId(): String = "vkgl"

    override fun getUniqueIdentifier(): String = "32b90d9c-18b2-455e-a376-6f5dde0c080b"

    override fun getRendererName(): String = "VKGL"

    override fun getMaxMCVersion(): String = "1.21.11"

    override fun getDisplayMaxMCVersion(): String = "1.21.11"

    override fun getRendererEnv(): Lazy<Map<String, String>> = lazy {
        mapOf(
            "POJAV_VKGL_LIB" to "libVKGL32.so"
        )
    }

    override fun getDlopenLibrary(): Lazy<List<String>> = lazy {
        listOf(
            "libVKGL32.so",
            "libVKGL32_EGL.so",
            "libglxshim.so"
        )
    }

    override fun getRendererLibrary(): String = "libglxshim.so"

    override fun getRendererEGL(): String = "libVKGL32_EGL.so"
}