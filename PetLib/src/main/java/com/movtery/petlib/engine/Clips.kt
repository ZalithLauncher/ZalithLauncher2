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

package com.movtery.petlib.engine

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

/** 随机子动画触发间隔（秒） */
internal const val SUB_INTERVAL: Float = 8f

/** 点击反应剪辑的播放时长（截取自完整数据） */
internal const val INTERACT_DURATION: Float = 0.5f

/** 剪辑时长（秒）：均匀网格按键数推算，一般时间轴取末值。 */
internal fun clipDuration(clip: RuntimeClip): Float = clip.duration

/** 在均匀时间网格上定位相邻旋转键并进行球面插值，直写数组槽（零分配）。 */
private fun sampleRotationUniform(
    keys: List<Quat>,
    fps: Float,
    t: Float,
    out: FloatArray,
    offset: Int,
) {
    val frame = max(t * fps, 0f)
    val last = keys.size - 1
    if (last == 0) {
        out[offset] = keys[0].x
        out[offset + 1] = keys[0].y
        out[offset + 2] = keys[0].z
        out[offset + 3] = keys[0].w
        return
    }
    val index = min(frame.toInt(), last - 1)
    val frac = (frame - index).coerceIn(0f, 1f)
    out[offset] = keys[index].x
    out[offset + 1] = keys[index].y
    out[offset + 2] = keys[index].z
    out[offset + 3] = keys[index].w
    slerpInto(
        out, offset,
        floatArrayOf(
            keys[index + 1].x, keys[index + 1].y,
            keys[index + 1].z, keys[index + 1].w,
        ),
        0, frac,
    )
}

/** 一般时间轴采样：对分查找所在区间后线性插值，直写数组槽（零分配）。 */
private fun sampleRotationGeneral(
    keys: List<Quat>,
    times: FloatArray,
    t: Float,
    out: FloatArray,
    offset: Int,
) {
    if (keys.size == 1) {
        out[offset] = keys[0].x
        out[offset + 1] = keys[0].y
        out[offset + 2] = keys[0].z
        out[offset + 3] = keys[0].w
        return
    }
    val (a, b) = bracket(times, t)
    out[offset] = keys[a].x
    out[offset + 1] = keys[a].y
    out[offset + 2] = keys[a].z
    out[offset + 3] = keys[a].w
    slerpInto(
        out, offset,
        floatArrayOf(keys[b].x, keys[b].y, keys[b].z, keys[b].w),
        0, fracBetween(times, a, b, t),
    )
}

private fun sampleTranslationUniform(
    keys: FloatArray,
    fps: Float,
    t: Float,
    out: FloatArray,
    offset: Int,
) {
    val count = keys.size / 3
    val frame = max(t * fps, 0f)
    val last = count - 1
    if (last == 0) {
        out[offset] = keys[0]
        out[offset + 1] = keys[1]
        out[offset + 2] = keys[2]
        return
    }
    val index = min(frame.toInt(), last - 1)
    val frac = (frame - index).coerceIn(0f, 1f)
    for (k in 0 until 3) {
        val a = keys[index * 3 + k]
        val b = keys[(index + 1) * 3 + k]
        out[offset + k] = a + (b - a) * frac
    }
}

private fun sampleTranslationGeneral(
    keys: FloatArray,
    times: FloatArray,
    t: Float,
    out: FloatArray,
    offset: Int,
) {
    if (keys.size == 3) {
        out[offset] = keys[0]
        out[offset + 1] = keys[1]
        out[offset + 2] = keys[2]
        return
    }
    val (a, b) = bracket(times, t)
    val frac = fracBetween(times, a, b, t)
    for (k in 0 until 3) {
        val va = keys[a * 3 + k]
        val vb = keys[b * 3 + k]
        out[offset + k] = va + (vb - va) * frac
    }
}

/** 找到 t 所在区间的两个键下标（夹取到端点）。 */
private fun bracket(times: FloatArray, t: Float): Pair<Int, Int> {
    // partition_point(|x| x <= t)：首个大于 t 的下标
    var low = 0
    var high = times.size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (times[mid] <= t) low = mid + 1 else high = mid
    }
    val upper = maxOf(low, 1).coerceAtMost(times.size - 1)
    return (upper - 1) to upper
}

private fun fracBetween(times: FloatArray, a: Int, b: Int, t: Float): Float {
    val span = times[b] - times[a]
    if (span <= 1e-9f) return 0f
    return ((t - times[a]) / span).coerceIn(0f, 1f)
}

/** 采样剪辑到节点局部姿态；未覆盖的节点保持静止位。 */
internal fun sampleInto(data: ModelData, clip: RuntimeClip, t: Float, snap: NodeSnapshot) {
    snap.resetRest(data)
    for ((node, channel) in clip.channels) {
        if (channel.rotation.isNotEmpty()) {
            when (val times = channel.rotationTimes) {
                is Gltf.Times.Uniform -> sampleRotationUniform(
                    channel.rotation, times.fps, t, snap.rotations, node * 4,
                )
                is Gltf.Times.General -> sampleRotationGeneral(
                    channel.rotation, times.times, t, snap.rotations, node * 4,
                )
                null -> continue
            }
        }
        if (channel.translation.isNotEmpty()) {
            when (val times = channel.translationTimes) {
                is Gltf.Times.Uniform -> sampleTranslationUniform(
                    channel.translation, times.fps, t, snap.translations, node * 3,
                )
                is Gltf.Times.General -> sampleTranslationGeneral(
                    channel.translation, times.times, t, snap.translations, node * 3,
                )
                null -> continue
            }
        }
    }
}

/** 把披风四元数分解为渲染端欧拉 (x, z)：目标旋转 = rotation(x, π, z)，
 * 即 Rx(x)·Ry(π)·Rz(z)，要求目标不含 y 分量（披风剪辑满足）。 */
internal fun capeEuler(q: Quat): Vec2 {
    // 矩阵列访问（glam Mat3 的 x/y/z_axis 即矩阵列）
    val m = Mat4.fromQuat(q)
    val x = atan2(m.zAxis.y, -m.zAxis.z)
    val z = atan2(m.yAxis.x, -m.xAxis.x)
    return Vec2(x, z)
}

/** 披风欧拉回组成节点局部四元数（行走/静止的程序化披风）。 */
internal fun capeQuat(x: Float, z: Float): Quat =
    flipQuat(rotation(x, PI.toFloat(), z))

/** [capeQuat] 的直写变体：写入数组槽，零分配。 */
internal fun capeQuatInto(x: Float, z: Float, out: FloatArray, offset: Int) {
    rotationInto(x, PI.toFloat(), z, out, offset)
    // flipQuat：(x, y, z, w) → (−x, y, −z, w)
    out[offset] = -out[offset]
    out[offset + 2] = -out[offset + 2]
}

/** xorshift64：Kotlin 的 Long 位移需用无符号右移对齐 Rust u64 语义。 */
internal fun nextRand(state: LongArray): Long {
    var x = state[0]
    x = x xor (x shl 13)
    x = x xor (x ushr 7)
    x = x xor (x shl 17)
    state[0] = x
    return x
}

/** 待机调度：基础 idle 循环，每 8 秒随机播一个子动画（不连续重复），
 * 播完淡回基础循环并重新计时。 */
internal class IdleClips private constructor(
    /** 基础循环的已播时间(采样点) */
    var baseTime: Float,
    /** 距下次随机子动画的秒数 */
    var countdown: Float,
    private var lastSub: Int?,
    private val rngState: LongArray,
) {
    companion object {
        fun seeded(seed: Long): IdleClips = IdleClips(0f, SUB_INTERVAL, null, longArrayOf(seed or 1L))

        fun create(): IdleClips = IdleClips(
            0f, SUB_INTERVAL, null,
            // 种子取纳秒低 32 位（对齐旧实现的 subsec_nanos），回放用 seedIdle 覆盖
            longArrayOf((System.nanoTime() and 0xFFFFFFFFL) or 1L),
        )
    }

    /** 基础循环推进一帧 */
    fun advanceBase(dt: Float, speed: Float, idle: RuntimeClip) {
        // Rust f32 % 与 Kotlin 浮点 % 语义一致（JVM frem）
        baseTime = (baseTime + min(dt * speed, 0.05f)) % clipDuration(idle)
    }

    /** tick：推进基础循环并检查随机子动画触发，返回子动画索引或 null。 */
    fun tick(dt: Float, speed: Float, subs: List<Int>, idle: RuntimeClip): Int? {
        advanceBase(dt, speed, idle)
        countdown -= min(dt, 0.05f)
        if (countdown <= 0f && subs.isNotEmpty()) {
            val index = pickSub(subs)
            lastSub = index
            countdown = SUB_INTERVAL
            return index
        }
        return null
    }

    /** 回到基础循环起点并重新计时 */
    fun reset() {
        baseTime = 0f
        countdown = SUB_INTERVAL
        lastSub = null
    }

    /** 一次性动作播完后的回归。 */
    fun rebase() {
        baseTime = 0f
        countdown = SUB_INTERVAL
    }

    fun rearm() {
        countdown = SUB_INTERVAL
    }

    /** 随机挑一个子动画，排除上一次播放的 */
    private fun pickSub(subs: List<Int>): Int {
        val count = subs.size
        if (count == 0) return 0
        val excluded = lastSub.takeIf { count > 1 }
        val pool = count - if (excluded != null) 1 else 0
        val pick = Math.floorMod(nextRand(rngState), pool.toLong()).toInt()
        return if (excluded != null && pick >= excluded) pick + 1 else pick
    }
}
