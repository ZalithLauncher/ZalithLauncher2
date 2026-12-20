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

package com.movtery.petlib

import android.graphics.Bitmap
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import androidx.core.graphics.createBitmap
import java.util.concurrent.atomic.AtomicBoolean

private const val STILL_TAG = "PetLib"

/** 静态出图姿势。角度单位为弧度，时间单位为秒。 */
data class StillPose(
    val clip: String = "wardrobe_idle",
    val yaw: Float = 0f,
    val warmupFrames: Int = 4,
    val frameDt: Float = 1f / 60f
)

/** 可取消的静态出图请求；取消后不交付结果。 */
class PetStillRequest internal constructor(
    private val cancelled: AtomicBoolean
) {
    val isCancelled: Boolean
        get() = cancelled.get()

    fun cancel() {
        cancelled.set(true)
    }
}

/** 单线程离屏 CPU 出图队列；模型解析缓存由 Rust 按 GLB 内容共享。 */
object PetStillRenderer {
    private val handler: Handler by lazy {
        val thread = HandlerThread("PetLibStillRender", Process.THREAD_PRIORITY_LOWEST)
        thread.start()
        Handler(thread.looper)
    }

    /**
     * 串行生成透明背景 Bitmap，回调在出图线程执行；失败返回 null，取消则不回调。
     */
    fun renderSkin(
        skin: ByteArray,
        arm: ArmModel?,
        width: Int = 256,
        height: Int = 512,
        pose: StillPose = StillPose(),
        cameraDistance: Float = 1f,
        onResult: (Bitmap?) -> Unit
    ): PetStillRequest = enqueue(skin, arm, null, width, height, pose, cameraDistance, onResult)

    /**
     * 串行生成披风展示静态图：模型穿戴指定披风纹理，cape 为 null 时不绘制披风；
     * 回调在出图线程执行，失败返回 null，取消则不回调。
     */
    fun renderCape(
        skin: ByteArray,
        arm: ArmModel?,
        cape: ByteArray?,
        width: Int = 256,
        height: Int = 512,
        pose: StillPose = StillPose(clip = "wardrobe_cape"),
        cameraDistance: Float = 1f,
        onResult: (Bitmap?) -> Unit
    ): PetStillRequest = enqueue(skin, arm, cape, width, height, pose, cameraDistance, onResult)

    private fun enqueue(
        skin: ByteArray,
        arm: ArmModel?,
        cape: ByteArray?,
        width: Int,
        height: Int,
        pose: StillPose,
        cameraDistance: Float,
        onResult: (Bitmap?) -> Unit
    ): PetStillRequest {
        require(width > 0 && height > 0) { "Still dimensions must be positive." }
        require(cameraDistance.isFinite() && cameraDistance >= 0.001f) {
            "cameraDistance must be finite and at least 0.001."
        }
        require(pose.clip.isNotBlank()) { "A clip name is required." }
        require(pose.yaw.isFinite()) { "Yaw must be finite." }
        require(pose.warmupFrames >= 0) { "warmupFrames must be non-negative." }
        require(pose.frameDt.isFinite() && pose.frameDt >= 0f) {
            "frameDt must be finite and non-negative."
        }
        val request = PetStillRequest(AtomicBoolean(false))
        val skinCopy = skin.clone()
        val capeCopy = cape?.clone()
        handler.post {
            if (request.isCancelled) return@post
            var ptr = 0L
            var bitmap: Bitmap? = null
            try {
                if (PetLibNative.isAvailable()) {
                    ptr = PetLibNative.nativeCreate(skinCopy, ArmModel.codeOf(arm))
                    if (prepare(ptr, capeCopy, pose, cameraDistance)) {
                        val output = createBitmap(width, height)
                        bitmap = output
                        PetLibNative.nativeRenderStill(
                            ptr, width, height, pose.warmupFrames, pose.frameDt, false, output
                        )
                    }
                }
            } catch (error: Exception) {
                bitmap?.recycle()
                bitmap = null
                Log.w(STILL_TAG, "Still rendering failed", error)
            } finally {
                if (ptr != 0L) PetLibNative.nativeDestroy(ptr)
            }
            if (request.isCancelled) {
                bitmap?.recycle()
            } else {
                val result = bitmap
                try {
                    onResult(result)
                } catch (error: Exception) {
                    result?.recycle()
                    Log.w(STILL_TAG, "Still result callback failed", error)
                }
            }
        }
        return request
    }

    private fun prepare(
        ptr: Long,
        cape: ByteArray?,
        pose: StillPose,
        cameraDistance: Float
    ): Boolean {
        // 披风纹理被拒绝时按出图失败处理
        cape?.let { bytes ->
            PetLibNative.nativeSetCape(ptr, bytes)?.let { error ->
                Log.w(STILL_TAG, "Cape rejected: $error")
                return false
            }
        }
        PetLibNative.nativeSetCameraDistance(ptr, cameraDistance)
        PetLibNative.nativeStopAnimation(ptr)
        PetLibNative.nativeSetTau(ptr, 0.001f, 0.001f, 0.001f, 0.001f)
        PetLibNative.nativeSetYaw(ptr, pose.yaw)
        PetLibNative.nativeStopClip(ptr, pose.clip)
        PetLibNative.nativeSetClipSpeed(ptr, pose.clip, 1f)
        PetLibNative.nativeSetClipWeight(ptr, pose.clip, 1f)
        val error = PetLibNative.nativePlayClip(ptr, pose.clip, 1f)
        if (error != null) {
            Log.w(STILL_TAG, "Still clip rejected: $error")
        }
        return error == null
    }
}
