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

package com.movtery.zalithlauncher.ui.screens.content.account

import android.content.Context
import android.graphics.Bitmap
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeThumbnailCache.Companion.cacheMutex
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jackhuang.hmcl.util.DigestUtils

/** UI 层衣橱缩略图缓存 */
class WardrobeThumbnailCache(context: Context) {
    private val directory = File(context.applicationContext.cacheDir, "wardrobe_thumbnails")

    /** 统一缓存键 */
    fun keyFor(spec: WardrobeThumbnailSpec, width: Int, height: Int, cameraDistance: Float): String {
        val model = spec.arm?.name ?: "auto"
        return DigestUtils.digestToString(
            "SHA-256",
            "$RENDER_VERSION|${spec.keyTag}|${spec.clip}|${width}x$height|${spec.contentHash}|$model|$cameraDistance".toByteArray()
        )
    }

    suspend fun get(key: String): File? = withContext(Dispatchers.IO) {
        cacheMutex.withLock {
            val file = File(directory, "$key.png")
            if (!file.isFile) return@withLock null
            // 访问时间只记在内存里：改写文件时间会让图片内存缓存键失效，导致重复解码
            lastAccess[key] = System.currentTimeMillis()
            file
        }
    }

    suspend fun put(key: String, bitmap: Bitmap): File = withContext(Dispatchers.IO) {
        cacheMutex.withLock {
            directory.mkdirs()
            val target = File(directory, "$key.png")
            val temp = File(directory, "$key.tmp")
            FileOutputStream(temp).use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.fd.sync()
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            trimLocked()
            target
        }
    }

    private fun trimLocked() {
        val files = directory.listFiles { file -> file.extension == "png" } ?: return
        var totalBytes = files.sumOf { it.length() }
        if (totalBytes <= MAX_CACHE_BYTES) return

        // 优先按内存中的最近访问时间淘汰；上次进程写入后未访问过的文件回退到写入时间
        files.sortedBy { lastAccess[it.nameWithoutExtension] ?: it.lastModified() }.forEach { file ->
            if (totalBytes <= MAX_CACHE_BYTES) return@forEach
            val length = file.length()
            if (file.delete()) {
                totalBytes -= length
                lastAccess.remove(file.nameWithoutExtension)
            }
        }
    }

    companion object {
        private const val RENDER_VERSION = 1
        private const val MAX_CACHE_BYTES = 64L * 1024L * 1024L
        private val cacheMutex = Mutex()

        /** 各缓存键的最近访问时间，由 [cacheMutex] 保护 */
        private val lastAccess = HashMap<String, Long>()
    }
}
