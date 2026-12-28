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

package com.movtery.zalithlauncher.game.version.mod

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.utils.file.calculateFileSha1
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.io.IOException
import org.apache.commons.io.FileUtils
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException

private const val TAG = "LocalMod"

/** 已禁用的模组的文件后缀 */
const val DISABLED_MOD_SUFFIX = ".disabled"

/** 本地模组信息 */
class LocalMod(
    /** 本地模组对应的文件 */
    modFile: File,

    /** 本地模组对应的文件的大小 */
    val fileSize: Long,

    /** 模组ID */
    val id: String,

    /** 模组所属的加载器 */
    val loader: ModLoader,

    /** 模组的显示名称 */
    val name: String,

    /** 模组描述 */
    val description: String? = null,

    /** 模组版本 */
    val version: String? = null,

    /** 模组的作者列表 */
    val authors: List<String>,

    /** 模组的图标 */
    val icon: ByteArray? = null,

    /**
     * 标记是否为非模组
     */
    val notMod: Boolean = false,

    /**
     * 是否从远端获取模组信息
     */
    val checkRemote: Boolean = true,
) {
    var file by mutableStateOf(modFile)
        private set

    /**
     * 禁用模组
     */
    suspend fun disable(): File? {
        if (file.isDisabled()) return null

        val newFile = File("${file.absolutePath}$DISABLED_MOD_SUFFIX")
        return toggleTo(newFile)
    }

    /**
     * 启用模组
     */
    suspend fun enable(): File? {
        val newFile = enabledMod(file)
        if (newFile == file) return null

        return toggleTo(newFile)
    }

    /**
     * 将当前文件重命名到目标位置
     *
     * 目标位置已有同名文件时，比对内容哈希决定合并还是另存
     */
    private suspend fun toggleTo(target: File): File? {
        val current = file

        if (!target.exists()) {
            if (!current.renameToSafely(target)) return null
            file = target
            return null
        }

        // 检查同名文件是否已存在
        val sameContent = runCatching {
            calculateFileSha1(current) == calculateFileSha1(target)
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrDefault(false)

        if (sameContent) {
            // 内容一致，保留已有文件，删除当前文件
            if (!current.delete()) return null
            return current
        }

        // 内容不同，以追加序号的方式另存，两个文件都会保留
        val renamed = uniqueSiblingName(target)
        if (!current.renameToSafely(renamed)) return null
        file = renamed
        return null
    }

    private fun uniqueSiblingName(target: File): File {
        val name = target.name
        val dot = name.lastIndexOf('.')
        val hasExt = dot > 0 && dot != name.length - 1
        val base = if (hasExt) name.substring(0, dot) else name
        val ext = if (hasExt) name.substring(dot) else ""

        var n = 1
        while (true) {
            val candidate = File(target.parentFile, "$base ($n)$ext")
            if (!candidate.exists()) return candidate
            n++
        }
    }

    private fun File.renameToSafely(dest: File): Boolean {
        return try {
            dest.parentFile?.mkdirs()
            Files.move(
                this.toPath(),
                dest.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            )
            true
        } catch (e: IOException) {
            Logger.warning(TAG, "Failed to rename file {$this} to $dest!", e)
            false
        }
    }
}

/**
 * 模组是否启用
 */
fun File.isEnabled(): Boolean = !absolutePath.endsWith(DISABLED_MOD_SUFFIX, ignoreCase = true)

/**
 * 模组是否禁用
 */
fun File.isDisabled(): Boolean = !this.isEnabled()

/**
 * 创建一个非模组文件
 */
fun createNotMod(file: File): LocalMod = LocalMod(
    modFile = file,
    fileSize = FileUtils.sizeOf(file),
    id = "",
    loader = ModLoader.UNKNOWN,
    name = file.name,
    description = null,
    version = null,
    authors = emptyList(),
    icon = null,
    notMod = true
)

fun enabledMod(file: File): File {
    if (file.isEnabled()) return file

    val currentPath = file.absolutePath
    val newPath = currentPath.dropLast(DISABLED_MOD_SUFFIX.length)
    return File(newPath)
}
