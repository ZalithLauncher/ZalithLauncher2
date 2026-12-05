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

package com.movtery.zalithlauncher.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.DefaultAlpha
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImage
import coil3.compose.useExistingImageAsPlaceholder
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import java.io.File

@Immutable
data class LocalImageModel(
    val file: File,
    val lastModified: Long,
    val length: Long,
    val revision: Long
) {
    /** 提交给 Coil 的内存缓存键 */
    val cacheKey: String = "zalith-local-image:${file.absolutePath}#$lastModified#$length#$revision"
}

/**
 * 读取本地图片文件的当前内容版本
 * @return 文件不存在或不是普通文件时返回 null
 */
fun localImageModelOf(file: File?): LocalImageModel? {
    if (file == null || !file.isFile) return null
    return LocalImageModel(
        file = file,
        lastModified = file.lastModified(),
        length = file.length(),
        revision = LocalFileRevisions.revisionOf(file)
    )
}

/**
 * 可观察的本地图片 model：文件被 [LocalFileRevisions.notifyChanged] 声明变化后，
 * 调用方会重组并重新读取文件元数据
 *
 * 文件元数据在组合期同步读取（仅 stat，不读内容），与文件大小和变更代次一起决定 model；
 * 文件未变化时由 [remember] 复用，不会重复读取。
 */
@Composable
fun rememberLocalImageModel(file: File?): LocalImageModel? {
    if (file == null) return null
    // 读取快照状态，文件变更通知后触发重组
    val revision = LocalFileRevisions.revisionOf(file)
    // 应用回到前台等场景下复核一次文件元数据，覆盖外部改写
    val revalidation = LocalFileRevisions.revalidationGeneration
    return remember(file.absolutePath, revision, revalidation) {
        localImageModelOf(file)
    }
}

/**
 * 渲染本地文件图片，并在文件内容变化后自动重新加载
 *
 * @param model 由 [rememberLocalImageModel] 提供
 * @param fallback 文件不存在或加载失败时显示的图片
 * @param crossfade 是否使用淡入淡出
 * @param allowHardware 是否允许硬件位图
 */
@OptIn(ExperimentalCoilApi::class)
@Composable
fun LocalImage(
    model: LocalImageModel?,
    modifier: Modifier = Modifier,
    fallback: Painter? = null,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
    alignment: Alignment = Alignment.Center,
    crossfade: Boolean = true,
    allowHardware: Boolean = true,
    alpha: Float = DefaultAlpha,
    colorFilter: ColorFilter? = null
) {
    if (model == null) {
        if (fallback != null) {
            Image(
                modifier = modifier,
                painter = fallback,
                contentDescription = contentDescription,
                contentScale = contentScale,
                alignment = alignment,
                alpha = alpha,
                colorFilter = colorFilter
            )
        }
        return
    }

    val context = LocalContext.current
    val request = remember(model, crossfade, allowHardware) {
        ImageRequest.Builder(context)
            .data(model.file)
            .memoryCacheKey(model.cacheKey)
            .crossfade(crossfade)
            .allowHardware(allowHardware)
            .useExistingImageAsPlaceholder(true) //替换图片时以旧图作为占位
            .build()
    }

    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        modifier = modifier,
        error = fallback,
        contentScale = contentScale,
        alignment = alignment,
        alpha = alpha,
        colorFilter = colorFilter
    )
}

/**
 * 本地文件内容版本表，任何覆盖、删除本地图片文件的操作，都必须在文件写入完成后调用
 * [notifyChanged]，否则正在显示该文件的组件不会刷新。
 */
object LocalFileRevisions {
    private val revisions = mutableStateMapOf<String, Long>()
    private var revalidation by mutableIntStateOf(0)

    /**
     * 全量复核代次，见 [revalidateAll]
     *
     * 读取 Compose 快照状态，因此代次变化会让所有本地图片重新读取文件元数据
     */
    val revalidationGeneration: Int get() = revalidation

    /**
     * 读取 Compose 快照状态，因此调用方会在 [notifyChanged] 后自动重组
     * @return 该路径的变更代次，初次读取时为 0
     */
    fun revisionOf(file: File): Long = revisions[file.absolutePath] ?: 0L

    /**
     * 声明文件的当前内容已变化，所有观察该文件的图片组件会重新读取文件
     */
    fun notifyChanged(vararg files: File?) {
        if (files.isEmpty()) return
        Snapshot.withMutableSnapshot {
            for (file in files) {
                if (file == null) continue
                val path = file.absolutePath
                revisions[path] = (revisions[path] ?: 0L) + 1L
            }
        }
    }

    /**
     * 让所有本地图片重新读取文件元数据
     */
    fun revalidateAll() {
        Snapshot.withMutableSnapshot {
            revalidation++
        }
    }
}