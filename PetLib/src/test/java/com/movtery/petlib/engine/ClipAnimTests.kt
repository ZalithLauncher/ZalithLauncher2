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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ClipTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    private fun data(): ModelData = ModelCache.builtinData(ArmModel.Classic)

    private fun allClips(data: ModelData): List<RuntimeClip> {
        val clips = ArrayList<RuntimeClip>()
        data.clip("idle")?.let { clips.add(it) }
        data.clip("interact")?.let { clips.add(it) }
        for (sub in data.clipsWithPrefix("idle_sub_")) {
            clips.add(data.clips[sub])
        }
        return clips
    }

    private fun sample(data: ModelData, clip: RuntimeClip, t: Float): NodeSnapshot {
        val snap = NodeSnapshot(data)
        sampleInto(data, clip, t, snap)
        return snap
    }

    /** 四元数与恒等的旋转角。 */
    private fun angle(q: Quat): Float = 2f * abs(acos(q.w.coerceIn(-1f, 1f)))

    @Test
    fun idleSampleStartsNearRest() {
        val data = data()
        val pose = sample(data, data.clip("idle")!!, 0f)
        val body = data.joint("Body")!!
        val head = data.joint("Head")!!
        val armL = data.joint("Left_Arm")!!
        val armR = data.joint("Right_Arm")!!
        assertTrue(angle(pose.rotationAt(body)) < 0.02f)
        assertTrue(angle(pose.rotationAt(head)) < 0.02f)
        assertTrue("left arm should hang at rest", angle(pose.rotationAt(armL)) < 0.05f)
        assertTrue("right arm should hang at rest", angle(pose.rotationAt(armR)) < 0.05f)
        // 躯干下沉（像素）
        assertTrue(pose.translationAt(body).y in -0.66f..-0.3f)
        assertTrue(abs(pose.translationAt(body).x) < 0.05f)
        // idle 无四肢平移通道：枢轴为骨架静止值
        val legL = data.joint("Left_Leg")!!
        val legR = data.joint("Right_Leg")!!
        assertVec3Near(Vec3(-5f, 10f, 0f), pose.translationAt(armL), 0.001f)
        assertVec3Near(Vec3(5f, 10f, 0f), pose.translationAt(armR), 0.001f)
        assertVec3Near(Vec3(-1.9f, 0f, 0f), pose.translationAt(legL), 0.001f)
        assertVec3Near(Vec3(1.9f, 0f, 0f), pose.translationAt(legR), 0.001f)
    }

    @Test
    fun subKeepsFeetVerticallyPlanted() {
        val data = data()
        val clip = data.clip("idle_sub_1")!!
        val duration = clipDuration(clip)
        val steps = 90
        val legL = data.joint("Left_Leg")!!
        val legR = data.joint("Right_Leg")!!
        for (i in 0..steps) {
            val pose = sample(data, clip, duration * i / steps.toFloat())
            for (pair in listOf(legL to -1.9f, legR to 1.9f)) {
                val node = pair.first
                val restX = pair.second
                // 脚 = 髋部(0,12,0) + 腿枢轴 + 腿摆动(绕髋点旋转)，与躯干位移无关
                val swing = pose.rotationAt(node).mulVec3(Vec3(0f, -12f, 0f))
                val foot = Vec3(0f, 12f, 0f) + pose.translationAt(node) + swing
                assertTrue("side $node at $i: foot y = ${foot.y}", abs(foot.y) < 0.3f)
                assertTrue(
                    "side $node at $i: foot x = ${foot.x}",
                    abs(foot.x - restX) < 0.05f,
                )
            }
        }
    }

    @Test
    fun capeEulerRoundtripsEveryKey() {
        val data = data()
        val cape = data.joint("Cape")!!
        for (clip in allClips(data)) {
            for ((node, channel) in clip.channels) {
                if (node != cape) continue
                for (key in channel.rotation) {
                    val q = flipQuat(key)
                    val e = capeEuler(q)
                    val restored = rotation(e.x, PI.toFloat(), e.y)
                    // 四元数双覆盖：按旋转角比较而非分量
                    assertTrue(
                        "cape euler roundtrip failed for $key: $e",
                        restored.angleBetweenForTest(q) < 0.01f,
                    )
                }
            }
        }
    }

    @Test
    fun capeRestMatchesSkeletonConvention() {
        // 披风静止欧拉必须落在骨架基准 (0.06π, 0) 附近，
        // 这是整套坐标系换算（180° 翻转 + 模型朝向）正确性的锚点。
        val data = data()
        val pose = sample(data, data.clip("idle")!!, 0f)
        val cape = data.joint("Cape")!!
        val e = capeEuler(flipQuat(pose.rotationAt(cape)))
        val base = PI.toFloat() * 0.06f
        assertTrue("cape x = ${e.x}", abs(e.x - base) < 0.15f)
        assertTrue("cape z = ${e.y}", abs(e.y) < 0.1f)
    }

    @Test
    fun clipSamplesStayFinite() {
        val data = data()
        for (clip in allClips(data)) {
            val duration = clipDuration(clip)
            val steps = ceil(duration / 0.033f).toInt()
            for (i in 0..steps) {
                val pose = sample(data, clip, duration * i / maxOf(steps, 1).toFloat())
                for (i in 0 until pose.nodeCount) {
            val q = pose.rotationAt(i)
                    assertTrue(q.x.isFinite() && q.y.isFinite() && q.z.isFinite() && q.w.isFinite())
                    assertTrue(abs(q.length() - 1f) < 0.001f)
                }
                for (i in 0 until pose.nodeCount) {
            val t = pose.translationAt(i)
                    assertTrue(t.x.isFinite() && t.y.isFinite() && t.z.isFinite())
                }
            }
        }
    }

    @Test
    fun idleLoopsSeamlessly() {
        val data = data()
        val clip = data.clip("idle")!!
        val duration = clipDuration(clip)
        val a = sample(data, clip, 0f)
        val b = sample(data, clip, duration)
        val body = data.joint("Body")!!
        val head = data.joint("Head")!!
        val armL = data.joint("Left_Arm")!!
        val cape = data.joint("Cape")!!
        assertTrue(a.rotationAt(body).absDiffEq(b.rotationAt(body), 0.001f))
        assertTrue(a.rotationAt(head).absDiffEq(b.rotationAt(head), 0.001f))
        assertTrue(a.rotationAt(armL).absDiffEq(b.rotationAt(armL), 0.001f))
        assertTrue(a.rotationAt(cape).absDiffEq(b.rotationAt(cape), 0.001f))
        assertVec3Near(b.translationAt(body), a.translationAt(body), 0.001f)
    }

    @Test
    fun subLimbPivotsReachAnimationData() {
        // idle_sub_1 的腿枢轴平移通道必须进入采样结果
        val data = data()
        val clip = data.clip("idle_sub_1")!!
        val duration = clipDuration(clip)
        val legL = data.joint("Left_Leg")!!
        val legR = data.joint("Right_Leg")!!
        var maxPivotZ = 0f
        for (i in 0..90) {
            val pose = sample(data, clip, duration * i / 90f)
            for (node in listOf(legL, legR)) {
                maxPivotZ = maxOf(maxPivotZ, abs(pose.translationAt(node).z))
            }
        }
        assertTrue("leg pivot z swing too small: $maxPivotZ", maxPivotZ > 0.5f)
    }

    @Test
    fun idleClipsSchedulerBasics() {
        val data = data()
        val idle = data.clip("idle")!!
        val subs = data.clipsWithPrefix("idle_sub_")
        val sched = IdleClips.seeded(0x2545F4914F6CDD1DL)
        // 8 秒触发
        var fired = false
        for (i in 0 until 8 * 60 + 2) {
            if (sched.tick(1f / 60f, 1f, subs, idle) != null) {
                fired = true
                break
            }
        }
        assertTrue(fired)
        assertTrue(
            "countdown should restart after firing",
            abs(sched.countdown - SUB_INTERVAL) < 1e-4f,
        )
    }
}

/** glam Quat::angle_between 容差安全移植。 */
private fun Quat.angleBetweenForTest(other: Quat): Float =
    2f * acos(normalize().dot(other.normalize()).coerceIn(-1f, 1f))

class AnimationTests {
    @Before
    fun setup() {
        installTestDecoder()
    }

    /** 旧渲染基(换基前)的行走公式,仅测试用:作为共轭映射校验的参照。 */
    private fun walkingReference(t: Float): AnimFrame {
        val armZ = PI.toFloat() * 0.02f
        return AnimFrame(
            bodyRot = Vec3.ZERO,
            headRot = Vec3(sin(t / 5f) * 0.1f, sin(t / 4f) * 0.2f, 0f),
            arms = arrayOf(
                Vec3(sin(t + PI.toFloat()) * 0.5f, 0f, cos(t) * 0.03f + armZ),
                Vec3(sin(t) * 0.5f, 0f, cos(t + PI.toFloat()) * 0.03f - armZ),
            ),
            legs = arrayOf(
                Vec3(sin(t) * 0.5f, 0f, 0f),
                Vec3(sin(t + PI.toFloat()) * 0.5f, 0f, 0f),
            ),
            bodyPos = Vec3.ZERO,
            headPos = 0f,
            capeX = sin(t / 1.5f) * 0.06f + PI.toFloat() * 0.06f,
            capeZ = null,
        )
    }

    @Test
    fun walkingMatchesConjugatedReference() {
        val conj = { q: Quat -> flipQuat(q).normalize() }
        val rot = { e: Vec3 -> rotation(e.x, e.y, e.z) }
        // 同旋判定:归一化四元数点积绝对值 ≈ 1(双覆盖取 abs)。
        val same = { a: Quat, b: Quat ->
            abs(abs(a.normalize().dot(b.normalize())) - 1f) < 1e-5f
        }
        for (i in 0 until 240) {
            val t = i / 30f
            val new = evaluateWalking(t)
            val old = walkingReference(t * 8f)
            for (j in 0 until 2) {
                assertTrue("arm $j at $t", same(rot(new.arms[j]), conj(rot(old.arms[j]))))
                assertTrue("leg $j at $t", same(rot(new.legs[j]), conj(rot(old.legs[j]))))
            }
            assertTrue(same(rot(new.headRot), conj(rot(old.headRot))))
            assertTrue(same(rot(new.bodyRot), conj(rot(old.bodyRot))))
            // 披风欧拉的取反已被组合里的 Ry(π) 吸收,换基前后同值
            assertTrue(abs(new.capeX - old.capeX) < 1e-5f)
        }
    }

    @Test
    fun walkingWrapsSeamlesslyAtFullPeriod() {
        val a = evaluateWalking(0f)
        val b = evaluateWalking(WALKING_PERIOD)
        for (j in 0 until 2) {
            assertTrue("arm $j", a.arms[j].absDiffEq(b.arms[j], 1e-3f))
            assertTrue("leg $j", a.legs[j].absDiffEq(b.legs[j], 1e-3f))
        }
        assertTrue(a.headRot.absDiffEq(b.headRot, 1e-3f))
        assertTrue(abs(a.capeX - b.capeX) < 1e-3f)
    }

    @Test
    fun walkingIsPeriodic() {
        val period = (2 * PI).toFloat() / 8f
        val a = evaluateWalking(13.7f)
        val b = evaluateWalking(13.7f + period)
        assertTrue(a.arms[0].absDiffEq(b.arms[0], 0.0001f))
        assertTrue(a.legs[1].absDiffEq(b.legs[1], 0.0001f))
    }

    @Test
    fun walkingArmsOpposeLegs() {
        // t = π/2 时左腿前摆最大,左臂应后摆(反相);原始基下前摆为负 x。
        val f = evaluateWalking((PI.toFloat() / 2f) / 8f)
        assertTrue(f.legs[0].x < -0.4f)
        assertTrue(f.arms[0].x > 0.4f)
    }

    @Test
    fun walkingUsesAbsoluteZWithoutRestSplay() {
        // 行走时手臂 z 分量是绝对值(约 ±0.093 弧度内),不含站姿外张。
        for (i in 0 until 240) {
            val f = evaluateWalking(i / 60f)
            assertTrue("${f.arms[0].z}", abs(f.arms[0].z) < 0.1f)
            assertTrue(abs(f.arms[1].z) < 0.1f)
        }
    }
}
