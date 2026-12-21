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

import com.movtery.petlib.ArmModel
import com.movtery.petlib.PetAnimation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PoseTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    private fun model(): ModelData = ModelCache.builtinData(ArmModel.Classic)

    private fun skeleton(): Skeleton = Skeleton(model()).apply {
        // 与 Rust 测试构建一致：固定待机调度种子，姿态断言不随随机子动画波动
        seedIdle(0x2545F4914F6CDD1DL)
    }

    private fun subActive(s: Skeleton): Boolean =
        s.tracks.any { it.source is Source.Sub && it.target == 1f }

    private fun activeSub(s: Skeleton): Int? =
        s.tracks.firstOrNull { it.source is Source.Sub && it.target == 1f }
            ?.let { (it.source as Source.Sub).index }

    @Test
    fun gazeRecentersAfterTargetRemoved() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        s.setGazeTarget(Vec2(400f, 100f))
        for (i in 0 until 120) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue(s.gaze.x > 0.01f)
        s.setGazeTarget(null)
        for (i in 120 until 600) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue("gaze = ${s.gaze}", s.gaze.x * s.gaze.x + s.gaze.y * s.gaze.y < 0.001f * 0.001f)
    }

    @Test
    fun randomSubSuspendsGazeUntilFinished() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        s.setGazeTarget(Vec2(900f, 100f))
        // 2 秒：注视收敛
        for (i in 0 until 120) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue(s.gaze.x * s.gaze.x + s.gaze.y * s.gaze.y > 0.01f * 0.01f)
        // 推进到子动画播放中（固定种子下 8 秒触发）
        for (i in 120 until 540) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue("sub must be playing at 9s", subActive(s))
        // 子动画期间移动光标：头部只跟剪辑，不追光标
        s.setGazeTarget(Vec2(100f, 400f))
        for (i in 540 until 570) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue("gaze must be suspended during sub", s.gaze.x == 0f && s.gaze.y == 0f)
        val head = s.model.joint("Head")!!
        assertTrue(
            "head must follow the clip during sub",
            s.rotationAt(head).absDiffEq(s.targets.rotationAt(head), 0.2f),
        )
        // 子动画播完（11 秒）：头部平滑转回新光标位置
        for (i in 570 until 800) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue("sub must have finished by 13.3s", !subActive(s))
        assertTrue(
            "gaze must resume after sub",
            s.gaze.x * s.gaze.x + s.gaze.y * s.gaze.y > 0.01f * 0.01f,
        )
    }

    @Test
    fun gazeFollowsDirectlyWithinTwistLimit() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        // 需求角在自然范围内：直接跟随，注视收敛到需求角本身。
        // 只跑 5 秒：8 秒起随机子动画会暂时接管头部。
        s.setGazeTarget(Vec2(920f, 262.5f))
        for (i in 0 until 300) {
            s.update(view, i / 60f, 1f / 60f)
        }
        val expected = s.solveGaze(GazeRig.legacy(view))
        assertTrue(abs(s.gaze.x - expected.x) < 0.001f)
    }

    @Test
    fun gazeAbandonsBeyondTwistLimit() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        // 需求扭角远超自然范围：放弃跟随，头部回正到身体朝向。
        s.setGazeTarget(Vec2(5000f, 262.5f))
        for (i in 0 until 600) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue("gaze = ${s.gaze}", s.gaze.x == 0f && s.gaze.y == 0f)
        val head = s.model.joint("Head")!!
        assertTrue(
            "head must realign with body",
            s.rotationAt(head).absDiffEq(s.targets.rotationAt(head), 0.2f),
        )
    }

    @Test
    fun backFacingCutsGazeWithHysteresis() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        s.setGazeTarget(Vec2(920f, 262.5f))
        // 全程压在 8 秒（首次随机子动画）之前：子动画会重置视线状态、
        // 结束后按新鲜状态重新评估切断锁存。
        for (i in 0 until 90) {
            s.update(view, i / 60f, 1f / 60f)
        }
        val expected = s.solveGaze(GazeRig.legacy(view))
        assertTrue(abs(s.gaze.x - expected.x) < 0.001f)
        // 背对：切断跟随，头部回正。
        s.setYawTarget(PI.toFloat())
        for (i in 90 until 180) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue(s.gaze.x == 0f && s.gaze.y == 0f)
        val head = s.model.joint("Head")!!
        assertTrue(
            "head must realign while back-facing",
            s.rotationAt(head).absDiffEq(s.targets.rotationAt(head), 0.2f),
        )
        // 拖回 82°（处于 75°~90° 迟滞区间）：保持切断。
        s.setYawTarget(82f.toRadiansF())
        for (i in 180 until 270) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue(
            "hysteresis must hold within (75°, 90°) from camera",
            s.gaze.x == 0f && s.gaze.y == 0f,
        )
        // 回到正面：恢复跟随。
        s.setYawTarget(0f)
        for (i in 270 until 420) {
            s.update(view, i / 60f, 1f / 60f)
        }
        val expected2 = s.solveGaze(GazeRig.legacy(view))
        assertTrue(abs(s.gaze.x - expected2.x) < 0.001f)
    }

    @Test
    fun gazeRulesMirrorForRightwardTurns() {
        // 上述规则的镜像：身体向右转、光标在屏幕左侧，判定量级必须一致。
        val s = skeleton()
        val view = Vec2(450f, 525f)
        // 需求角超夹角上限、未过扭：贴在负向夹角上限。
        s.setGazeTarget(Vec2(-443f, 262.5f))
        for (i in 0 until 90) {
            s.update(view, i / 60f, 1f / 60f)
        }
        val expected = s.solveGaze(GazeRig.legacy(view))
        assertTrue(abs(s.gaze.x - expected.x) < 0.001f)
        // 需求扭角远超自然范围：放弃。
        s.setGazeTarget(Vec2(-4500f, 262.5f))
        for (i in 90 until 180) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue("gaze = ${s.gaze}", s.gaze.x == 0f && s.gaze.y == 0f)
        // 光标回到可跟随位置，继续背对切断的验证。
        s.setGazeTarget(Vec2(-443f, 262.5f))
        // 背对（负方向）切断。
        s.setYawTarget(-PI.toFloat())
        for (i in 180 until 270) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue(s.gaze.x == 0f && s.gaze.y == 0f)
        // 拖回 -82°（处于 -90°~-75° 迟滞区间）：保持切断。
        s.setYawTarget(-82f.toRadiansF())
        for (i in 270 until 360) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue(
            "hysteresis must hold within (-90°, -75°) from camera",
            s.gaze.x == 0f && s.gaze.y == 0f,
        )
        // 回到正面：恢复跟随，看向左侧光标。
        s.setYawTarget(0f)
        for (i in 360 until 450) {
            s.update(view, i / 60f, 1f / 60f)
        }
        val expected2 = s.solveGaze(GazeRig.legacy(view))
        assertTrue(abs(s.gaze.x - expected2.x) < 0.001f)
    }

    @Test
    fun fastFullTurnDragKeepsDirection() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val tau = (2 * PI).toFloat()
        // 18 帧内把目标拖过一整圈(整宽快拖)
        var prev = s.modelYaw()
        var total = 0f
        for (i in 1..18) {
            s.setYawTarget(i / 18f * tau)
            s.update(view, i / 60f, 1f / 60f)
            // 规范化意义下的帧间位移必须始终朝拖拽方向
            val step = wrapPi(s.modelYaw() - prev)
            assertTrue("yaw reversed at frame $i: $step", step > -1e-6f)
            total += step
            prev = s.modelYaw()
        }
        // 松手后继续沿同方向收敛到整圈目标
        for (i in 18 until 180) {
            s.update(view, i / 60f, 1f / 60f)
            val step = wrapPi(s.modelYaw() - prev)
            total += step
            prev = s.modelYaw()
        }
        assertTrue("must have chased the full turn: $total", total > tau - 0.1f)
        // 稳定后视觉停在整圈位置(与起点同相)
        assertTrue(abs(wrapPi(s.modelYaw())) < 0.05f)
    }

    @Test
    fun modelYawApproachesTarget() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        s.setYawTarget(PI.toFloat() / 2f)
        for (i in 0 until 600) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue(abs(s.modelYaw() - PI.toFloat() / 2f) < 0.001f)
    }

    @Test
    fun recenteredHeadAlignsWithBody() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        s.setYawTarget(PI.toFloat() / 2f)
        for (i in 0 until 600) {
            s.update(view, i / 60f, 1f / 60f)
        }
        // 无输入时头部与身体朝向对齐（仅存动画摆动），不额外朝相机偏转。
        // 子动画的头部摆动存在 τ_recenter 量级的追踪滞后，容差随之放宽。
        val head = s.model.joint("Head")!!
        assertTrue(
            "head=${s.rotationAt(head)} sway=${s.targets.rotationAt(head)}",
            s.rotationAt(head).absDiffEq(s.targets.rotationAt(head), 0.2f),
        )
    }

    @Test
    fun interactOverridesThenReturns() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        for (i in 0 until 60) {
            s.update(view, i / 60f, 1f / 60f)
        }
        s.playInteract()
        s.playInteract() // 播放中重复调用无效
        assertEquals(
            1,
            s.tracks.count { it.source is Source.Interact },
        )
        s.update(view, 1.01f, 1f / 60f)
        // 0.5 秒后结束：回归基础动画并重新计时随机子动画
        for (i in 1 until 40) {
            s.update(view, 1.01f + i / 60f, 1f / 60f)
        }
        assertTrue(
            "interact must end after 0.5s",
            !s.tracks.any { it.source is Source.Interact && it.target == 1f },
        )
        // 结束后重新计时（当帧起倒计时已扣除若干帧的推进量）
        assertTrue(
            "sub countdown must be re-armed after interact",
            s.idleClips.countdown > SUB_INTERVAL - 0.5f,
        )
    }

    /** 一次性动画播完时基础轨道未淡出（interact 期间一直在底下混），
     * 基础相位必须保持冻结值继续，而非全权重下跳回循环起点。 */
    @Test
    fun oneshotFinishKeepsBaseIdlePhase() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val dt = 1f / 60f
        var now = 0f
        // 2 秒：idle 相位推进到循环中段（0.1, 3-0.1）之间
        for (i in 0 until 120) {
            s.update(view, now, dt)
            now += dt
        }
        val idleDur = clipDuration(s.model.clip("idle")!!)
        val phase = s.idleClips.baseTime
        assertTrue("phase $phase must be mid-loop", phase > 0.1f && phase < idleDur - 0.1f)

        s.playInteract()
        // 0.5 秒 = 30 帧后 interact 定格：结束当帧起 tick 恢复（+1 帧）
        for (i in 0 until 30) {
            s.update(view, now, dt)
            now += dt
        }
        assertTrue(
            "base phase must continue from frozen value, got ${s.idleClips.baseTime}",
            abs(s.idleClips.baseTime - (phase + dt)) < 0.02f && s.idleClips.baseTime > 1f,
        )
    }

    /** 同上：行走基础轨道的相位在 interact 结束后不得归零。 */
    @Test
    fun oneshotFinishKeepsWalkingPhase() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val dt = 1f / 60f
        var now = 0f
        s.playAnimation(PetAnimation.Walking, 1f, true)
        for (i in 0 until 120) {
            s.update(view, now, dt)
            now += dt
        }
        val phase = s.tracks.first { it.source is Source.Walking }.time

        s.playInteract()
        for (i in 0 until 30) {
            s.update(view, now, dt)
            now += dt
        }
        val after = s.tracks.first { it.source is Source.Walking }.time
        val expected = (phase + 0.5f) % WALKING_PERIOD
        assertTrue(
            "walking phase must keep advancing, got $after, expected $expected",
            abs(after - expected) < 0.02f,
        )
    }

    @Test
    fun playAnimationKeepsInteractUntilFinished() {
        // interact 是 0.5 秒一次性动作：切换基础动画不打断它，
        // 播完后淡回到切换后的动画。停止动画则立即撤销它。
        val s = skeleton()
        val view = Vec2(450f, 525f)
        for (i in 0 until 60) {
            s.update(view, i / 60f, 1f / 60f)
        }
        s.playInteract()
        s.playAnimation(PetAnimation.Walking, 1f, true)
        s.update(view, 1.01f, 1f / 60f)
        assertTrue(
            "switch must not cancel interact",
            s.tracks.any { it.source is Source.Interact && it.target == 1f },
        )
        for (i in 1 until 40) {
            s.update(view, 1.01f + i / 60f, 1f / 60f)
        }
        assertTrue(!s.tracks.any { it.source is Source.Interact && it.target == 1f })

        s.playInteract()
        s.stopAnimation()
        assertTrue(
            "stop must cancel interact",
            !s.tracks.any { it.source is Source.Interact && it.target == 1f },
        )
    }

    @Test
    fun longRunStaysFinite() {
        // 10 虚拟分钟：注视持续输入、周期性 interact/压扁、待机与行走交替,
        // 宿主时钟取一年后的巨值(长 uptime 场景,精度极差),
        // 全程不得出现非有限值、姿态发散或轨道泄漏。
        val s = skeleton()
        val view = Vec2(450f, 525f)
        s.setGazeTarget(Vec2(600f, 200f))
        val hugeNow = 86_400f * 365f
        for (i in 0 until 60 * 60 * 10) {
            if (i % 900 == 300) {
                s.playInteract()
            }
            if (i % 1800 == 0) {
                s.squashTap(hugeNow)
            }
            if (i % 3600 == 0) {
                if ((i / 3600) % 2 == 0) {
                    s.playAnimation(PetAnimation.Walking, 1f, true)
                } else {
                    s.playAnimation(PetAnimation.Idle, 1f, true)
                }
            }
            s.update(view, hugeNow + i / 60f, 1f / 60f)
            for (i in 0 until s.rotations.size / 4) {
                val q = s.rotationAt(i)
                assertTrue(
                    q.x.isFinite() && q.y.isFinite() && q.z.isFinite() && q.w.isFinite(),
                )
            }
            for (i in 0 until s.translations.size / 3) {
                val t = s.translationAt(i)
                assertTrue(t.x.isFinite() && t.y.isFinite() && t.z.isFinite())
            }
            assertTrue(s.squash.isFinite())
            assertTrue("tracks must stay bounded: ${s.tracks.size}", s.tracks.size <= 4)
            assertTrue(s.tracks.all { it.weight in 0f..1f })
        }
        val head = s.model.joint("Head")!!
        assertTrue(
            "head must stay normalized",
            abs(s.rotationAt(head).length() - 1f) < 0.001f,
        )
    }

    /** 压扁/摆臂的相位计时不得依赖宿主绝对时钟。 */
    @Test
    fun squashAndSwingSurviveHugeHostClock() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val huge = 86_400f * 365f // 一年的秒数
        s.squashTap(huge)
        s.click(huge)
        for (i in 0 until 30) {
            s.update(view, huge + i / 60f, 1f / 60f)
        }
        assertTrue("squash must finish", s.squashPhase == null)
        assertTrue("swing must finish", s.swingElapsed == null)
        assertTrue(
            "squash must return to full height",
            abs(s.squash - 1f) < 1e-6f,
        )
    }

    /** 行走轨道时间按整周期回绕:跨过回绕点后姿态与连续累计同相。 */
    @Test
    fun walkingTimeWrapsInSkeleton() {
        val s = skeleton()
        s.playAnimation(PetAnimation.Walking, 1f, true)
        s.tracks.firstOrNull { it.source is Source.Walking }?.let { base ->
            base.time = WALKING_PERIOD - 0.01f
        }
        val view = Vec2(450f, 525f)
        for (i in 0 until 30) {
            s.update(view, i / 60f, 1f / 60f)
        }
        val track = s.tracks.first { it.source is Source.Walking }
        assertTrue("walking time must stay wrapped", track.time < WALKING_PERIOD)
        val f = evaluateWalking(track.time)
        val expected = rotation(f.arms[0].x, f.arms[0].y, f.arms[0].z)
        val armL = s.model.joint("Left_Arm")!!
        assertTrue(s.rotationAt(armL).absDiffEq(expected, 1e-4f))
    }

    @Test
    fun snapshotBuffersSurviveTrackChanges() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        // 覆盖单轨道、交叉淡化与一次性动作：快照容器实例保持稳定不重建。
        val expectedTranslations = s.translations
        val expectedRotations = s.rotations
        val expectedTargets = s.targets
        val expectedScratch = s.scratch
        for (i in 0 until 240) {
            if (i == 30) {
                s.playAnimation(PetAnimation.Walking, 1f, true)
            }
            if (i == 90) {
                s.playInteract()
            }
            s.update(view, i / 60f, 1f / 60f)
            assertTrue(expectedTranslations === s.translations)
            assertTrue(expectedRotations === s.rotations)
            assertTrue(expectedTargets === s.targets)
            assertTrue(expectedScratch === s.scratch)
        }
    }

    @Test
    fun animationSwitchBlendsFromCurrentPose() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        for (i in 0 until 60) {
            s.update(view, i / 60f, 1f / 60f)
        }
        val armL = s.model.joint("Left_Arm")!!
        val before = s.rotationAt(armL)
        s.playAnimation(PetAnimation.Walking, 0.8f, true)
        s.update(view, 1.01f, 1f / 60f)
        // 切换瞬间不应直接跳到行走目标。
        val f = evaluateWalking(0.08f)
        val walking = rotation(f.arms[0].x, f.arms[0].y, f.arms[0].z)
        assertTrue(before.absDiffEq(s.rotationAt(armL), 0.4f))
        assertTrue(!s.rotationAt(armL).absDiffEq(walking, 0.0001f))
        for (i in 2 until 180) {
            s.update(view, 1f + i / 60f, 1f / 60f)
        }
        // 交叉淡入淡出完成后只剩行走轨道,姿态与轨道时间严格一致。
        assertEquals(1, s.tracks.size)
        assertTrue(s.tracks[0].source is Source.Walking)
        val f2 = evaluateWalking(s.tracks[0].time)
        val walking2 = rotation(f2.arms[0].x, f2.arms[0].y, f2.arms[0].z)
        assertTrue(s.rotationAt(armL).absDiffEq(walking2, 0.0001f))
    }

    @Test
    fun squashTapsRestartFromFullHeight() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        s.squashTap(0f)
        for (i in 0 until 6) {
            s.update(view, i / 60f, 1f / 60f)
        }
        val mid = s.squash
        assertTrue(mid < 1f)
        // 连续点按：重启后脉冲回到满高。
        s.squashTap(0.1f)
        s.update(view, 0.11f, 1f / 60f)
        assertTrue(s.squash > mid)
    }

    @Test
    fun schedulerFiresSubAfterIntervalAndReturns() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val dt = 1f / 60f
        var now = 0f
        // 8 秒后触发子动画（允许 ±0.1s）
        var firedAt = -1
        for (i in 0 until 600) {
            s.update(view, now, dt)
            now += dt
            if (subActive(s)) {
                firedAt = i
                break
            }
        }
        assertTrue("sub must fire within 10s", firedAt >= 0)
        assertTrue(
            "fired at ${firedAt * dt}",
            abs(firedAt * dt - SUB_INTERVAL) < 0.1f,
        )
        // 子动画 3 秒后淡回基础循环
        var returned = false
        for (i in 0 until 220) {
            s.update(view, now, dt)
            now += dt
            if (!subActive(s)) {
                returned = true
                break
            }
        }
        assertTrue("sub must return to base after ~3s", returned)
        // 回归后一个完整间隔内不再触发
        for (i in 0 until 470) {
            s.update(view, now, dt)
            now += dt
            assertTrue(!subActive(s))
        }
    }

    /** 子动画播完后必须淡回基础待机循环,而非落到静止姿态。 */
    @Test
    fun subFinishFadesBackToBaseIdle() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val dt = 1f / 60f
        var now = 0f
        // 等首个子动画触发(固定种子下 8 秒)
        for (i in 0 until 8 * 60) {
            s.update(view, now, dt)
            now += dt
        }
        assertTrue("sub must have fired", subActive(s))
        // 播完子动画(3 秒)并等淡出结束
        for (i in 0 until 3 * 60 + 30) {
            s.update(view, now, dt)
            now += dt
        }
        assertTrue(!subActive(s))
        assertTrue(
            "base track must be revived: ${s.tracks}",
            s.tracks.any { it.isBase() && it.target == 1f },
        )
        // 再跑 1 秒:姿态必须是 idle 剪辑(躯干下沉),静止姿态的躯干平移 y 为 0
        for (i in 0 until 60) {
            s.update(view, now, dt)
            now += dt
        }
        val body = s.model.joint("Body")!!
        assertTrue(
            "must fade back to idle clip, body y = ${s.translationAt(body).y}",
            s.translationAt(body).y < -0.3f,
        )
    }

    @Test
    fun schedulerNeverRepeatsLastSub() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val dt = 0.05f
        var last: Int? = null
        var fired = 0
        var prevActive = false
        var now = 0f
        while (fired < 12) {
            s.update(view, now, dt)
            now += dt
            assertTrue("scheduler stalled", now < 600f)
            val active = activeSub(s)
            if (active != null && !prevActive) {
                fired++
                if (last != null) {
                    assertTrue(
                        "sub must not repeat consecutively",
                        last != active,
                    )
                }
                last = active
            }
            prevActive = active != null
        }
    }

    @Test
    fun playAnimationRestartsIdleSchedule() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val dt = 1f / 60f
        var now = 0f
        for (i in 0 until 500) {
            s.update(view, now, dt)
            now += dt
        }
        s.playAnimation(PetAnimation.Idle, 1f, true)
        // 重启后重新计时:一个完整间隔内不触发
        for (i in 0 until 470) {
            s.update(view, now, dt)
            now += dt
            assertTrue("fired early at frame $i", !subActive(s))
        }
    }

    @Test
    fun baseIdleTimeWrapsForLooping() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val duration = clipDuration(s.model.clip("idle")!!)
        // 覆盖多轮循环与子动画穿插:基础采样时间必须始终落在循环长度内
        var now = 0f
        for (i in 0 until 400) {
            s.update(view, now, 0.05f)
            now += 0.05f
            assertTrue(
                "base time ${s.idleClips.baseTime} must wrap within $duration",
                s.idleClips.baseTime in 0f..duration,
            )
        }
    }

    @Test
    fun schedulerRunsIndefinitely() {
        // 20 虚拟分钟:子动画持续触发(不因时间累计而停摆),
        // 基础循环相位持续回绕(不冻结在末帧)。
        val s = skeleton()
        val view = Vec2(450f, 525f)
        val dt = 1f / 60f
        var subFires = 0
        var phaseWraps = 0
        var lastIdleTime = 0f
        var prevActive = false
        var now = 0f
        for (i in 0 until 60 * 60 * 20) {
            s.update(view, now, dt)
            now += dt
            val active = subActive(s)
            if (!active) {
                if (s.idleClips.baseTime < lastIdleTime) {
                    phaseWraps++
                }
                lastIdleTime = s.idleClips.baseTime
            } else if (!prevActive) {
                subFires++
            }
            prevActive = active
        }
        assertTrue("subs must keep firing: $subFires", subFires > 100)
        assertTrue("idle must keep looping: $phaseWraps", phaseWraps > 300)
    }

    /** 腿挂静态髋部:躯干位移(含 idle 的 -0.64px 下沉)不得出现在脚上。 */
    @Test
    fun bodyMotionDoesNotCarryLegs() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        for (i in 0 until 180) {
            s.update(view, i / 60f, 1f / 60f)
        }
        // idle 阶段躯干持续下沉,腿枢轴必须保持在髋部静止位置。
        val body = s.model.joint("Body")!!
        val legL = s.model.joint("Left_Leg")!!
        val legR = s.model.joint("Right_Leg")!!
        assertTrue(
            "idle body must sink: ${s.translationAt(body).y}",
            s.translationAt(body).y < -0.3f,
        )
        assertVec3Near(s.model.nodes[legL].restTranslation, s.translationAt(legL), 0f)
        assertVec3Near(s.model.nodes[legR].restTranslation, s.translationAt(legR), 0f)
    }

    /** 停止动画后所有轨道淡出,输出收敛到静止姿态。 */
    @Test
    fun stopFadesToRestPose() {
        val s = skeleton()
        val view = Vec2(450f, 525f)
        for (i in 0 until 60) {
            s.update(view, i / 60f, 1f / 60f)
        }
        s.stopAnimation()
        for (i in 60 until 120) {
            s.update(view, i / 60f, 1f / 60f)
        }
        assertTrue("tracks must drain: ${s.tracks}", s.tracks.isEmpty())
        val body = s.model.joint("Body")!!
        assertVec3Near(
            s.model.nodes[body].restTranslation,
            s.translationAt(body),
            0.001f,
        )
        val capeE = capeEuler(flipQuat(s.rotationAt(s.model.joint("Cape")!!)))
        assertTrue(abs(capeE.x - PI.toFloat() * 0.06f) < 0.01f)
    }

    /** 行走时头部俯仰摆动的幅度保持原版观感（配方未变的回归锚点）。 */
    @Test
    fun walkingHeadSwayMatchesReferenceRange() {
        val s = skeleton()
        s.playAnimation(PetAnimation.Walking, 1f, true)
        val view = Vec2(450f, 525f)
        val head = s.model.joint("Head")!!
        var maxX = 0f
        for (i in 0 until 1200) {
            s.update(view, i / 60f, 1f / 60f)
            val x = eulerX(s.rotationAt(head))
            maxX = maxOf(maxX, abs(x))
        }
        // skinview3d 行走头部摆幅 ±0.1 弧度
        assertTrue("head sway = $maxX", abs(maxX - 0.1f) < 0.02f)
    }

    /** 仅测试用的小角度欧拉抽取。 */
    private fun eulerX(q: Quat): Float {
        val m = Mat4.fromQuat(q)
        return asin(m.zAxis.y)
    }
}
