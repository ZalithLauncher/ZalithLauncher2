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
import com.movtery.petlib.PetStillRenderer
import com.movtery.petlib.PetStillRequest
import com.movtery.petlib.StillPose
import com.movtery.zalithlauncher.ui.components.calculatePetCameraDistance
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WardrobeThumbnailRenderer(context: Context) {
    private val appContext = context.applicationContext
    private val cache = WardrobeThumbnailCache(appContext)
    private val renderMutex = Mutex()

    suspend fun render(spec: WardrobeThumbnailSpec, widthPx: Int): File = renderMutex.withLock {
        val heightPx = widthPx * WARDROBE_RENDER_HEIGHT_RATIO
        val cameraDistance = calculatePetCameraDistance(widthPx, heightPx, 0f)
        val key = cache.keyFor(spec, widthPx, heightPx, cameraDistance)
        cache.get(key)?.let { return@withLock it }

        val bitmap = when (spec) {
            is WardrobeThumbnailSpec.Skin ->
                renderSkinStill(spec, cameraDistance, widthPx, heightPx)
            is WardrobeThumbnailSpec.Cape ->
                renderCapeStill(spec, cameraDistance, widthPx, heightPx)
        }
        try {
            cache.put(key, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun renderSkinStill(
        spec: WardrobeThumbnailSpec.Skin,
        cameraDistance: Float,
        widthPx: Int,
        heightPx: Int
    ): Bitmap {
        // 纹理读取在进入出图协程前完成，出图回调不再挂起
        val skin = spec.skinBytes(appContext)
        return awaitStill { onResult ->
            PetStillRenderer.renderSkin(
                skin = skin,
                arm = spec.arm,
                width = widthPx,
                height = heightPx,
                cameraDistance = cameraDistance,
                pose = StillPose(clip = spec.clip),
                onResult = onResult
            )
        }
    }

    private suspend fun renderCapeStill(
        spec: WardrobeThumbnailSpec.Cape,
        cameraDistance: Float,
        widthPx: Int,
        heightPx: Int
    ): Bitmap {
        val skin = spec.skinBytes(appContext)
        val cape = spec.capeBytes(appContext)
        return awaitStill { onResult ->
            PetStillRenderer.renderCape(
                skin = skin,
                arm = spec.arm,
                cape = cape,
                width = widthPx,
                height = heightPx,
                cameraDistance = cameraDistance,
                pose = StillPose(clip = spec.clip),
                onResult = onResult
            )
        }
    }

    private suspend fun awaitStill(launch: ((Bitmap?) -> Unit) -> PetStillRequest): Bitmap =
        suspendCancellableCoroutine { continuation ->
            val onResult: (Bitmap?) -> Unit = { bitmap ->
                if (continuation.isActive) {
                    if (bitmap != null) {
                        continuation.resume(bitmap)
                    } else {
                        continuation.resumeWithException(IOException("Still rendering failed"))
                    }
                } else {
                    bitmap?.recycle()
                }
            }
            val request = launch(onResult)
            continuation.invokeOnCancellation { request.cancel() }
        }
}
