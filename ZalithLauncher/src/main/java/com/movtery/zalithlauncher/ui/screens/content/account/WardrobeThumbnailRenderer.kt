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
import com.movtery.petlib.PetStillRenderer
import com.movtery.petlib.StillPose
import com.movtery.zalithlauncher.game.account.wardrobe.toArmModel
import com.movtery.zalithlauncher.ui.components.calculatePetCameraDistance
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class WardrobeThumbnailRenderer(context: Context) {
    private val appContext = context.applicationContext
    private val cache = WardrobeThumbnailCache(appContext)
    private val renderMutex = Mutex()

    suspend fun render(slot: WardrobeSlot, widthPx: Int): File = renderMutex.withLock {
        val heightPx = widthPx * WARDROBE_RENDER_HEIGHT_RATIO
        val skin = readSkin(slot)
        val arm = slot.model.toArmModel()
        val cameraDistance = calculatePetCameraDistance(widthPx, heightPx, 0f)
        val key = cache.keyFor(skin, arm, cameraDistance, widthPx, heightPx)
        cache.get(key)?.let { return@withLock it }

        val bitmap = renderStill(skin, arm, cameraDistance, widthPx, heightPx)
        try {
            cache.put(key, bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun readSkin(slot: WardrobeSlot): ByteArray = withContext(Dispatchers.IO) {
        when {
            slot.file != null -> slot.file.readBytes()
            slot.assetPath != null -> appContext.assets.open(slot.assetPath).use { it.readBytes() }
            else -> throw IOException("Skin source is missing: ${slot.id}")
        }
    }

    private suspend fun renderStill(
        skin: ByteArray,
        arm: ArmModel?,
        cameraDistance: Float,
        widthPx: Int,
        heightPx: Int
    ): Bitmap = suspendCancellableCoroutine { continuation ->
        val request = PetStillRenderer.render(
            skin = skin,
            arm = arm,
            width = widthPx,
            height = heightPx,
            cameraDistance = cameraDistance,
            pose = StillPose(clip = "wardrobe_idle")
        ) { bitmap ->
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
        continuation.invokeOnCancellation { request.cancel() }
    }
}
