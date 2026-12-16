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
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.content.account

import android.content.Context
import android.graphics.Bitmap
import com.movtery.petlib.ArmModel
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jackhuang.hmcl.util.DigestUtils

/** UI 层衣橱缩略图缓存，所有文件均可随时重新生成。 */
class WardrobeThumbnailCache(context: Context) {
    private val directory = File(context.applicationContext.cacheDir, "wardrobe_thumbnails")

    fun keyFor(skin: ByteArray, arm: ArmModel?, cameraDistance: Float): String {
        val skinHash = DigestUtils.digestToString("SHA-256", skin)
        val model = arm?.name ?: "auto"
        return DigestUtils.digestToString(
            "SHA-256",
            "$RENDER_VERSION|$POSE_VERSION|${WIDTH}x$HEIGHT|$skinHash|$model|$cameraDistance".toByteArray()
        )
    }

    suspend fun get(key: String): File? = withContext(Dispatchers.IO) {
        cacheMutex.withLock {
            val file = File(directory, "$key.png")
            if (!file.isFile) return@withLock null
            file.setLastModified(System.currentTimeMillis())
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

        files.sortedBy { it.lastModified() }.forEach { file ->
            if (totalBytes <= MAX_CACHE_BYTES) return@forEach
            val length = file.length()
            if (file.delete()) totalBytes -= length
        }
    }

    companion object {
        const val WIDTH = 256
        const val HEIGHT = 512
        private const val RENDER_VERSION = 1
        private const val POSE_VERSION = "wardrobe_idle_initial"
        private const val MAX_CACHE_BYTES = 64L * 1024L * 1024L
        private val cacheMutex = Mutex()
    }
}
