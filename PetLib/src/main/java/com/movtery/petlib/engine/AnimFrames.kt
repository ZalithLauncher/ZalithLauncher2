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
import kotlin.math.cos
import kotlin.math.sin

/** 单帧动画姿态。
 * 所有欧拉角为绝对值，弧度 (x, y, z)，XYZ 序，原始 GLTF 基 */
class AnimFrame(
    /** 躯干方块欧拉旋转。 */
    val bodyRot: Vec3,
    /** 头部欧拉旋转。 */
    val headRot: Vec3,
    /** 双臂欧拉旋转 [左, 右]。 */
    val arms: Array<Vec3>,
    /** 双腿欧拉旋转 [左, 右]。 */
    val legs: Array<Vec3>,
    /** 躯干方块位置增量。 */
    val bodyPos: Vec3,
    /** 头部位置增量（仅 y）。 */
    val headPos: Float,
    /** 披风欧拉 x。 */
    val capeX: Float,
    /** 披风欧拉 z；null 表示不触碰骨架当前值。 */
    val capeZ: Float?,
) {
    companion object {
        /** resetJoints 等价的静止姿态 */
        fun rest(): AnimFrame = AnimFrame(
            bodyRot = Vec3.ZERO,
            headRot = Vec3.ZERO,
            arms = arrayOf(Vec3.ZERO, Vec3.ZERO),
            legs = arrayOf(Vec3.ZERO, Vec3.ZERO),
            bodyPos = Vec3.ZERO,
            headPos = 0f,
            capeX = PI.toFloat() * 0.06f,
            capeZ = 0f,
        )
    }
}

/** 行走动画的整周期(秒):头/臂/腿/披风各正弦分量周期的最小公倍数。
 * 累计时间按此回绕,避免长时运行后的 f32 相位精度损失。 */
internal const val WALKING_PERIOD: Float = 15f * PI.toFloat()

/** t 为累计动画时间（秒，已含速度缩放）。 */
internal fun evaluateWalking(t: Float): AnimFrame = walking(t * 8f)

/** 行走动画，移植 skinview3d 的 WalkingAnimation。
 * 欧拉为原始 GLTF 基(x/z 相对 skinview3d 渲染基取反)。 */
private fun walking(t: Float): AnimFrame {
    val armZ = PI.toFloat() * 0.02f
    return AnimFrame(
        bodyRot = Vec3.ZERO,
        headRot = Vec3(
            -sin(t / 5f) * 0.1f,
            sin(t / 4f) * 0.2f,
            0f,
        ),
        arms = arrayOf(
            Vec3(
                -sin(t + PI.toFloat()) * 0.5f,
                0f,
                -(cos(t) * 0.03f + armZ),
            ),
            Vec3(
                -sin(t) * 0.5f,
                0f,
                -(cos(t + PI.toFloat()) * 0.03f - armZ),
            ),
        ),
        legs = arrayOf(
            Vec3(-sin(t) * 0.5f, 0f, 0f),
            Vec3(-sin(t + PI.toFloat()) * 0.5f, 0f, 0f),
        ),
        bodyPos = Vec3.ZERO,
        headPos = 0f,
        capeX = sin(t / 1.5f) * 0.06f + PI.toFloat() * 0.06f,
        capeZ = null,
    )
}
