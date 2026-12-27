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
package com.movtery.zalithlauncher.coroutine

import java.io.File

/**
 * 任务流附加信息，任务流在执行过程中按需记录的各类信息
 */
sealed interface TaskFlowInfo {
    /**
     * 任务流的目标安装信息
     * 安装游戏版本类任务流，在执行过程中明确记录
     * @param installDir 目标安装目录（游戏版本所在的 versions 目录）
     * @param versionFolderName 目标版本文件夹目录名称
     */
    data class InstallTarget(
        val installDir: File,
        val versionFolderName: String
    ) : TaskFlowInfo {
        /**
         * 目标版本文件夹的完整路径
         */
        val versionFolder: File get() = File(installDir, versionFolderName)

        /**
         * 判断给定的安装目录与版本文件夹名称，是否正是本安装目标
         */
        fun matches(installDir: File, versionFolderName: String): Boolean {
            return this.versionFolderName == versionFolderName &&
                    this.installDir.isSameDirectoryAs(installDir)
        }
    }
}

/**
 * 在目标安装信息集合中，判断指定的安装目录与版本文件夹名称是否命中其中任意一项
 */
fun Set<TaskFlowInfo.InstallTarget>.containsTarget(installDir: File, versionFolderName: String): Boolean =
    any { it.matches(installDir, versionFolderName) }

/**
 * 判断两个文件路径是否指向同一个目录
 */
private fun File.isSameDirectoryAs(other: File): Boolean =
    runCatching {
        canonicalFile == other.canonicalFile
    }.getOrElse {
        absoluteFile == other.absoluteFile
    }
