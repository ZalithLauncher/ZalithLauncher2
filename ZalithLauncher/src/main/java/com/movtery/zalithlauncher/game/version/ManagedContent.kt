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

package com.movtery.zalithlauncher.game.version

import android.content.Context
import java.io.File

/**
 * 可由内容管理器统一管理的版本内容
 */
interface ManagedContent {
    /** 内容对应的文件 */
    val file: File

    /**
     * 列表项的稳定 key
     */
    val key: String

    /**
     * 按名称搜索时是否匹配
     */
    fun matchesQuery(query: String, context: Context?): Boolean
}