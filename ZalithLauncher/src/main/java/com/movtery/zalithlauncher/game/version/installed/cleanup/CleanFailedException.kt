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

package com.movtery.zalithlauncher.game.version.installed.cleanup

import java.io.File
import java.io.IOException

/**
 * 文件清理失败异常
 * @param files 无法清理的文件
 */
class CleanFailedException(
    val files: List<File>
) : IOException()

/**
 * 清理被主动中止异常
 * @param reason 中止原因，用于向用户展示可读提示
 */
class CleanupAbortedException(
    val reason: Reason
) : IOException() {
    enum class Reason {
        /** 版本列表正在刷新，尚不可靠 */
        VERSIONS_REFRESHING,

        /** 没有已安装的版本，无法判断哪些文件是冗余的 */
        NO_VERSIONS,

        /** 未能收集到任何版本所需的游戏文件，无法判断哪些文件是冗余的 */
        NO_GAME_FILES
    }
}
