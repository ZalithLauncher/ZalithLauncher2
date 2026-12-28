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

import com.movtery.petlib.PetAnimation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.sin
import kotlin.math.sqrt

/** 攻击动画时长 (20 tick/s 下的 6 tick) */
internal const val SWING_SECONDS: Float = 0.30f

/** 压扁脉冲时长(0.08 上升 + 0.20 回落) */
internal const val SQUASH_SECONDS: Float = 0.28f

internal const val TAU_GAZE: Float = 0.10f
internal const val TAU_YAW: Float = 0.15f

/** 动画轨道交叉淡入淡出时长(秒)。 */
internal const val FADE_SECONDS: Float = 0.2f

internal const val TAU_RECENTER: Float = 0.35f

/** 原始 GLTF 基 → 渲染基的 180°Y 根共轭(即 GLTF 骨架里
 * blockbench_export 节点的旋转)：四元数 (x, y, z, w) → (−x, y, −z, w)。 */
internal fun flipQuat(q: Quat): Quat = Quat.fromXYZW(-q.x, q.y, -q.z, q.w)

/** 背对切断阈值：偏航相对摄像机方向超过此角放弃跟随。 */
internal val GAZE_OFF_YAW: Float = 90f.toRadiansF()
/** 背对恢复阈值：拖回此角以内才恢复（迟滞）。 */
internal val GAZE_ON_YAW: Float = 75f.toRadiansF()
/** 过扭放弃阈值：头-身相对水平扭角超过此角放弃跟随。 */
internal val GAZE_TWIST_OFF: Float = 60f.toRadiansF()
/** 过扭恢复阈值（迟滞）。 */
internal val GAZE_TWIST_ON: Float = 50f.toRadiansF()

internal fun wrapPi(angle: Float): Float {
    val twoPi = (2 * PI).toFloat()
    val a = angle % twoPi
    return if (a > PI.toFloat()) {
        a - twoPi
    } else if (a < -PI.toFloat()) {
        a + twoPi
    } else {
        a
    }
}

/** 相机正面基准偏航。角色静止时头部以此角度朝向相机。 */
internal fun frontYaw(): Float = atan2(30f, 70f)

/** 欧拉角（弧度，XYZ 序）转四元数。 */
internal fun rotation(x: Float, y: Float, z: Float): Quat = Quat.fromEulerXYZ(x, y, z)

private fun smooth(t: Float): Float {
    val t = t.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 压扁脉冲包络:0.08 秒平滑下压,0.20 秒平滑回落 */
private fun squashPulse(phase: Float): Float =
    if (phase < 0.08f) {
        smooth(phase / 0.08f)
    } else {
        1f - smooth((phase - 0.08f) / 0.20f)
    }

/** 相机基准四元数：把角色正面基准对齐到投影相机的屏幕平面（纯常量）。 */
internal val VIEW_QUAT: Quat = Quat.fromRotationY(frontYaw()) *
    Quat.fromRotationX(-atan(23f / sqrt(30f * 30f + 70f * 70f)))

/** 兼容包装：历史调用点的函数形式。 */
internal fun viewQuat(): Quat = VIEW_QUAT

/** 具名关节索引（模型契约名，null 表示该模型缺少此关节）。 */
private class Joints(
    val body: Int?,
    val head: Int?,
    val arms: Array<Int?>,
    val legs: Array<Int?>,
    val cape: Int?,
) {
    companion object {
        fun resolve(model: ModelData): Joints = Joints(
            body = model.joint("Body"),
            head = model.joint("Head"),
            arms = arrayOf(model.joint("Left_Arm"), model.joint("Right_Arm")),
            legs = arrayOf(model.joint("Left_Leg"), model.joint("Right_Leg")),
            cape = model.joint("Cape"),
        )
    }
}

/** 节点局部姿态快照：全部节点的平移（像素，平铺 x3）与旋转（GLTF 基四元数，平铺 x4）。
 * 全部操作原地写，杜绝逐帧对象分配。 */
internal class NodeSnapshot(val nodeCount: Int) {
    /** 节点局部平移（模型像素），平铺 x3；原地写。 */
    val translations = FloatArray(nodeCount * 3)
    /** 节点局部旋转（GLTF 基四元数），平铺 x4；原地写。 */
    val rotations = FloatArray(nodeCount * 4)

    /** 静止姿态：平移取节点静止值，旋转取恒等。渲染端对未驱动节点
     * 回退 glTF 静止旋转；驱动节点由骨架完全给定。 */
    constructor(model: ModelData) : this(model.nodes.size) {
        resetRest(model)
    }

    /** 按节点取平移（只读新对象；热路径请直读 translations 槽位）。 */
    fun translationAt(node: Int): Vec3 {
        val base = node * 3
        return Vec3(translations[base], translations[base + 1], translations[base + 2])
    }

    /** 按节点取旋转（只读新对象；热路径请直读 rotations 槽位）。 */
    fun rotationAt(node: Int): Quat {
        val base = node * 4
        return Quat(rotations[base], rotations[base + 1], rotations[base + 2], rotations[base + 3])
    }

    fun setTranslation(node: Int, v: Vec3) {
        val base = node * 3
        translations[base] = v.x
        translations[base + 1] = v.y
        translations[base + 2] = v.z
    }

    fun addTranslationY(node: Int, delta: Float) {
        translations[node * 3 + 1] += delta
    }

    fun setRotation(node: Int, q: Quat) {
        val base = node * 4
        rotations[base] = q.x
        rotations[base + 1] = q.y
        rotations[base + 2] = q.z
        rotations[base + 3] = q.w
    }

    fun resetRest(model: ModelData) {
        for ((index, node) in model.nodes.withIndex()) {
            translations[index * 3] = node.restTranslation.x
            translations[index * 3 + 1] = node.restTranslation.y
            translations[index * 3 + 2] = node.restTranslation.z
        }
        rotations.fill(0f)
        for (index in 0 until nodeCount) {
            rotations[index * 4 + 3] = 1f
        }
    }

    /** 复用现有容量复制另一姿态。 */
    fun copyFrom(other: NodeSnapshot) {
        other.translations.copyInto(translations)
        other.rotations.copyInto(rotations)
    }

    /** 将另一姿态按权重混入当前快照：平移 lerp、旋转 slerp，全部原地写。 */
    fun blendInPlace(other: NodeSnapshot, t: Float) {
        for (i in translations.indices) {
            translations[i] = translations[i] + (other.translations[i] - translations[i]) * t
        }
        for (i in 0 until nodeCount) {
            slerpInto(rotations, i * 4, other.rotations, i * 4, t)
        }
    }
}

/** 动作来源 */
internal sealed class Source {
    /** 基础待机循环 */
    object Idle : Source()

    /** 行走 */
    object Walking : Source()

    /** 随机待机子动画 */
    class Sub(val index: Int) : Source()

    /** 点击反应 */
    object Interact : Source()
}

/** 一条动画轨道：来源、本地时间与淡入淡出权重。 */
internal class Track(
    val source: Source,
    var time: Float,
    var weight: Float,
    var target: Float,
    /** 一次性轨道的定格时长；循环轨道为 INFINITY */
    val duration: Float,
) {
    fun isBase(): Boolean = source is Source.Idle || source is Source.Walking

    fun isOneshot(): Boolean = source is Source.Sub || source is Source.Interact

    companion object {
        fun looping(source: Source): Track = Track(source, 0f, 1f, 1f, Float.POSITIVE_INFINITY)

        fun oneshot(source: Source, duration: Float): Track = Track(source, 0f, 0f, 1f, duration)

        /** 权重从 0 淡入的循环轨道(一次性动作结束后重建基础动画用) */
        fun baseFadeIn(source: Source): Track = Track(source, 0f, 0f, 1f, Float.POSITIVE_INFINITY)
    }
}

/** 注视目标：屏幕模式每帧经活相机反投影；场景模式为世界固定点。 */
internal sealed class GazeTarget {
    object None : GazeTarget()
    class Screen(val point: Vec2) : GazeTarget()
    class Scene(val point: Vec3) : GazeTarget()
}

/** 注视解算上下文：活相机视图基、观察距离与方位偏移。
 * 旧固定机位与场景相机都折算为同一组量，解算端只有一条代码路径。 */
internal class GazeRig internal constructor(
    val basis: ViewBasis,
    /** 观察距离（顶点像素单位） */
    val distancePx: Float,
    /** 相机方位角相对旧固定机位的偏移（弧度；背对切断用） */
    val yawOffset: Float,
) {
    companion object {
        /** 旧固定机位（与历史解算逐位一致）。 */
        fun legacy(view: Vec2): GazeRig =
            GazeRig(legacyBasis(view), LEGACY_VIEW_DISTANCE, 0f)

        /** 带竖直注视点偏移的旧固定机位，注视反投影与渲染共用同一组基。 */
        fun legacyWithCamera(view: Vec2, distance: Float, targetYOffset: Float): GazeRig {
            val clamped = maxOf(distance, 1e-3f)
            return GazeRig(
                legacyBasisWithCamera(view, clamped, targetYOffset),
                LEGACY_VIEW_DISTANCE * clamped,
                0f,
            )
        }

        /** 使用已经计算好的场景视图基构造注视上下文。 */
        fun fromView(camera: SceneCamera, basis: ViewBasis): GazeRig = GazeRig(
            basis,
            camera.distance * PIXELS_PER_UNIT,
            camera.azimuth.toRadiansF() - frontYaw(),
        )
    }
}

/** 手动动画对象的播放状态（门面控制，本层推进时间与权重）。 */
internal class ManualState(
    val clip: Int,
    var time: Float,
    var speed: Float,
    var loop: Boolean,
    var playing: Boolean,
    var weight: Float,
    var targetWeight: Float,
)

/** 姿态状态：动画轨道混合、手动动画层，以及注视/偏航/压扁/摆臂等程序化效果。
 * 每帧经 update / updateWithRig 推进，输出节点局部平移（像素）与旋转。 */
internal class Skeleton internal constructor(
    /** 臂型切换时由 setSkin 重新绑定模型数据 */
    internal var model: ModelData,
) {
    private val joints: Joints = Joints.resolve(model)

    /** 随机子动画剪辑索引（文档序） */
    private val subIndices: List<Int> = model.clipsWithPrefix("idle_sub_")

    /** 基础待机剪辑索引 */
    private val idleIndex: Int? = model.clipIndexOf("idle")

    var tauGaze: Float = TAU_GAZE
    var tauYaw: Float = TAU_YAW
    /** 动画轨道交叉淡入淡出时长(秒) */
    var fadeSeconds: Float = FADE_SECONDS
    var tauRecenter: Float = TAU_RECENTER
    /** 注视夹角限制（弧度，水平 / 垂直）。 */
    var headRange: Vec2 = Vec2(60f.toRadiansF(), 53f.toRadiansF())
    /** 压扁深度百分比（0..=30）。 */
    var squashDepth: Float = 5f

    private var gazeTargetState: GazeTarget = GazeTarget.None
    private var yawTarget: Float = 0f

    /** 当前基础动画；null 为停止（静止姿态）。三元组 = (动画, 速度, 头随注视)。 */
    private var animation: Triple<PetAnimation, Float, Boolean>? = Triple(PetAnimation.Idle, 1f, true)

    /** 动画轨道：活跃轨道与淡出中的旧轨道并存，按插入序混合。
     * 初始即有基础待机循环轨道（对齐 Skeleton::new）。 */
    internal val tracks = ArrayList<Track>().apply { add(Track.looping(Source.Idle)) }

    /** 待机调度（基础循环时间 + 随机子动画计时） */
    internal var idleClips: IdleClips = IdleClips.create()

    /** 平滑后的注视增量（弧度，水平 / 垂直）。 */
    internal var gaze: Vec2 = Vec2.ZERO
    /** 背对切断锁存：越过切断角置位，拖回恢复角以下复位。 */
    private var gazeYawCut: Boolean = false
    /** 过扭切断锁存：需求扭角越过放弃角置位，回到恢复角以内复位。 */
    private var gazeTwistCut: Boolean = false
    private var modelYawState: Float = 0f
    /** 压扁脉冲已进行时间(秒)，null 为未播放 */
    internal var squashPhase: Float? = null

    // 逐帧输出，渲染端消费：节点局部平移（像素，平铺 x3）与旋转（GLTF 基四元数，平铺 x4）。
    // 已驱动的关节由本层完全给定；未驱动节点渲染端回退静止值。
    val translations: FloatArray
    val rotations: FloatArray

    /** 按节点取输出平移（只读新对象；热路径请直读 translations 槽位）。 */
    fun translationAt(node: Int): Vec3 =
        Vec3(translations[node * 3], translations[node * 3 + 1], translations[node * 3 + 2])

    /** 按节点取输出旋转（只读新对象；热路径请直读 rotations 槽位）。 */
    fun rotationAt(node: Int): Quat = Quat(
        rotations[node * 4], rotations[node * 4 + 1],
        rotations[node * 4 + 2], rotations[node * 4 + 3],
    )

    /** 按节点写输出旋转（渲染端覆写与测试使用）。 */
    fun setRotation(node: Int, q: Quat) {
        rotations[node * 4] = q.x
        rotations[node * 4 + 1] = q.y
        rotations[node * 4 + 2] = q.z
        rotations[node * 4 + 3] = q.w
    }

    /** 混合后的目标姿态（注视合成与测试读取） */
    internal val targets: NodeSnapshot
    /** 单条轨道采样与静止回退的复用缓冲 */
    internal val scratch: NodeSnapshot
    /** 头部最终局部旋转（注视平滑状态） */
    private var headSlerp: Quat = Quat.IDENTITY
    /** 披风欧拉 z 的当前值（行走通道的 "保持当前" 语义） */
    private var capeZ: Float = 0f
    internal var squash: Float = 1f
        private set
    internal var bodyYaw: Float = 0f
        private set

    /** 攻击摆臂已进行时间(秒)，null 为未播放 */
    internal var swingElapsed: Float? = null
    internal var swingProgress: Float = 0f
        private set
    private var swingSide: Int = 1

    /** 手动动画对象（并行权重混合层；常规调度不受影响） */
    private val manual = ArrayList<ManualState>()

    init {
        val rest = NodeSnapshot(model)
        translations = rest.translations.copyOf()
        rotations = rest.rotations.copyOf()
        targets = NodeSnapshot(model).apply { copyFrom(rest) }
        scratch = rest
    }

    /** 注视目标：屏幕像素（随活相机逐帧反投影）。 */
    fun setGazeTarget(target: Vec2?) {
        gazeTargetState = target?.let { GazeTarget.Screen(it) } ?: GazeTarget.None
    }

    /** 注视目标：场景空间固定点（世界坐标，模型互看用）。 */
    fun setGazeScene(target: Vec3?) {
        gazeTargetState = target?.let { GazeTarget.Scene(it) } ?: GazeTarget.None
    }

    /** 设置偏航目标角。 */
    fun setYawTarget(yaw: Float) {
        yawTarget += wrapPi(yaw - yawTarget)
    }

    fun modelYaw(): Float = modelYawState

    /** 以固定种子重建待机调度，供确定性回放。 */
    fun seedIdle(seed: Long) {
        idleClips = IdleClips.seeded(seed)
    }

    internal fun headFollow(): Boolean {
        // 随机子动画期间头部交给剪辑演绎，不追光标
        // 结束后视线状态已清零，按 τ_gaze 重新收敛回当前光标。
        val follow = animation?.third ?: false
        return follow && tracks.none { it.source is Source.Sub && it.target == 1f }
    }

    /** 播放动画。 */
    fun playAnimation(id: PetAnimation, speed: Float, headFollow: Boolean) {
        for (track in tracks) {
            if (track.isBase() || track.source is Source.Sub) {
                track.target = 0f
            }
        }
        val source: Source = when (id) {
            PetAnimation.Idle -> Source.Idle
            PetAnimation.Walking -> Source.Walking
        }
        tracks.add(Track.looping(source))
        animation = Triple(id, maxOf(speed, 0.01f), headFollow)
        idleClips.reset()
    }

    /** 停止动画。 */
    fun stopAnimation() {
        animation = null
        for (track in tracks) {
            track.target = 0f
        }
        idleClips.reset()
    }

    /** 播放点击反应动画；播放中（未定格）重复调用无效果。 */
    fun playInteract() {
        if (tracks.any {
                it.source is Source.Interact && it.target == 1f && it.time < it.duration
            }
        ) {
            return
        }
        for (track in tracks) {
            if (track.isOneshot()) {
                track.target = 0f
            }
        }
        tracks.add(Track.oneshot(Source.Interact, INTERACT_DURATION))
    }

    /** 播放点按压扁。`now` 仅为兼容保留，内部使用有界相位计时。 */
    fun squashTap(now: Float) {
        squashPhase = 0f
        squash = 1f
    }

    /** 播放攻击摆臂。`now` 仅为兼容保留，内部使用有界相位计时。 */
    fun click(now: Float) {
        swingElapsed = 0f
        swingProgress = 0f
        bodyYaw = 0f
    }

    /** 推进所有轨道。 */
    private fun advance(dt: Float) {
        var finished = false
        for (track in tracks) {
            if (!track.isOneshot()) {
                continue
            }
            track.time = (track.time + minOf(dt, 0.05f)).coerceAtMost(track.duration)
            if (track.target == 1f && track.time >= track.duration) {
                track.target = 0f
                finished = true
            }
        }
        if (finished) {
            // 基础轨道若已在淡出完成后被回收（取权重最大的基础轨道，并列取后者）
            var base: Track? = null
            for (t in tracks) {
                if (t.isBase() && (base == null || t.weight >= base.weight)) {
                    base = t
                }
            }
            if (base != null) {
                base.target = 1f
                if (animation?.first == PetAnimation.Idle) {
                    idleClips.rearm()
                }
            } else {
                // 基础轨道已回收：从循环起点淡入重建，相位归零被淡入掩盖。
                val current = animation
                if (current?.first == PetAnimation.Idle) {
                    idleClips.rebase()
                }
                if (current != null) {
                    val source: Source = when (current.first) {
                        PetAnimation.Idle -> Source.Idle
                        PetAnimation.Walking -> Source.Walking
                    }
                    tracks.add(Track.baseFadeIn(source))
                }
            }
        }

        // 基础循环推进
        val current = animation
        when {
            current?.first == PetAnimation.Idle -> {
                val speed = current.second
                val oneshotActive = tracks.any { it.isOneshot() && it.target == 1f }
                val fired = if (oneshotActive) {
                    null
                } else {
                    val idleClip = idleIndex?.let { model.clips[it] }
                    idleClip?.let { idleClips.tick(dt, speed, subIndices, it) }
                }
                if (fired != null) {
                    for (track in tracks) {
                        if (track.isBase()) {
                            track.target = 0f
                        }
                    }
                    val duration = subIndices.getOrNull(fired)
                        ?.let { clipDuration(model.clips[it]) } ?: 0f
                    tracks.add(Track.oneshot(Source.Sub(fired), duration))
                }
            }
            current?.first == PetAnimation.Walking -> {
                val speed = current.second
                tracks.firstOrNull { it.source is Source.Walking }?.let { base ->
                    // 按整周期回绕:长时间行走不会损失 f32 相位精度
                    base.time = (base.time + minOf(dt * speed, 0.05f)) % WALKING_PERIOD
                }
            }
        }

        // 权重线性斜坡与轨道回收。
        val rate = maxOf(dt / fadeSeconds, 0f)
        var i = 0
        while (i < tracks.size) {
            val track = tracks[i]
            if (track.weight < track.target) {
                track.weight = minOf(track.weight + rate, track.target)
            } else if (track.weight > track.target) {
                track.weight = maxOf(track.weight - rate, track.target)
            }
            if (track.weight > 0f || track.target > 0f) {
                i++
            } else {
                tracks.removeAt(i)
            }
        }
    }

    /** 静止姿态：全部节点取静止 TR，披风取骨架基准欧拉 (0.06π, 0)。 */
    private fun restSnapshotInto(snap: NodeSnapshot) {
        snap.resetRest(model)
        joints.cape?.let { cape ->
            snap.setRotation(cape, capeQuat(PI.toFloat() * 0.06f, 0f))
        }
    }

    private fun sampleTrackInto(track: Track, capeZ: Float, snap: NodeSnapshot) {
        when (val source = track.source) {
            is Source.Idle -> {
                val idle = model.clip("idle")
                if (idle == null) {
                    restSnapshotInto(snap)
                    return
                }
                sampleInto(model, idle, idleClips.baseTime, snap)
            }
            is Source.Walking -> {
                snapshotFromFrameInto(evaluateWalking(track.time), capeZ, snap)
            }
            is Source.Sub -> {
                val clipIndex = subIndices.getOrNull(source.index)
                if (clipIndex == null) {
                    restSnapshotInto(snap)
                    return
                }
                sampleInto(model, model.clips[clipIndex], track.time, snap)
            }
            is Source.Interact -> {
                val interact = model.clip("interact")
                if (interact == null) {
                    restSnapshotInto(snap)
                    return
                }
                sampleInto(model, interact, track.time, snap)
            }
        }
    }

    /** 把行走等程序化欧拉帧折算成节点局部姿态（GLTF 基）。
     * 全部直写数组槽，零对象分配。 */
    private fun snapshotFromFrameInto(frame: AnimFrame, capeZ: Float, snap: NodeSnapshot) {
        restSnapshotInto(snap)
        joints.body?.let { body ->
            rotationInto(frame.bodyRot.x, frame.bodyRot.y, frame.bodyRot.z, snap.rotations, body * 4)
            snap.setTranslation(body, frame.bodyPos)
        }
        joints.head?.let { head ->
            rotationInto(frame.headRot.x, frame.headRot.y, frame.headRot.z, snap.rotations, head * 4)
            snap.addTranslationY(head, frame.headPos)
        }
        joints.arms.forEachIndexed { slot, node ->
            node?.let {
                val e = frame.arms[slot]
                rotationInto(e.x, e.y, e.z, snap.rotations, it * 4)
            }
        }
        joints.legs.forEachIndexed { slot, node ->
            node?.let {
                val e = frame.legs[slot]
                rotationInto(e.x, e.y, e.z, snap.rotations, it * 4)
            }
        }
        joints.cape?.let { cape ->
            capeQuatInto(frame.capeX, frame.capeZ ?: capeZ, snap.rotations, cape * 4)
        }
    }

    /** 按权重混合所有轨道，权重之和不足 1 的部分回落到静止姿态 */
    private fun blended() {
        val capeZ = this.capeZ
        var accWeight = 0f
        var hasAcc = false
        for (track in tracks) {
            if (track.weight <= 0f) {
                continue
            }
            sampleTrackInto(track, capeZ, scratch)
            if (hasAcc) {
                targets.blendInPlace(scratch, track.weight / (accWeight + track.weight))
            } else {
                targets.copyFrom(scratch)
                hasAcc = true
            }
            accWeight += track.weight
        }
        // 手动动画与自动轨道使用同一套权重归一化规则。
        for (state in manual) {
            if (state.weight <= 0f) {
                continue
            }
            sampleInto(model, model.clips[state.clip], state.time, scratch)
            if (hasAcc) {
                targets.blendInPlace(scratch, state.weight / (accWeight + state.weight))
            } else {
                targets.copyFrom(scratch)
                hasAcc = true
            }
            accWeight += state.weight
        }
        if (accWeight < 1f) {
            restSnapshotInto(scratch)
            if (!hasAcc) {
                targets.copyFrom(scratch)
            }
            targets.blendInPlace(scratch, 1f - accWeight)
        }
    }

    /** 逐帧推进。
     * `now` 仅为兼容保留，内部计时全部由帧间隔 `dt` 驱动;
     * `view` 为输出视图尺寸（像素），注视目标坐标与之同空间。
     * 等效于旧固定机位的注视上下文。 */
    fun update(view: Vec2, now: Float, dt: Float) {
        updateWithRig(GazeRig.legacy(view), dt)
    }

    /** 场景路径入口：注视解算经活相机视图基。 */
    fun updateWithRig(rig: GazeRig, dt: Float) {
        // 负间隔非法：平滑系数与动画进度都不允许倒退。
        val dt = maxOf(dt, 0f)
        advance(dt)
        blended()
        System.arraycopy(targets.translations, 0, translations, 0, targets.translations.size)
        System.arraycopy(targets.rotations, 0, rotations, 0, targets.rotations.size)

        // 整体偏航平滑。
        modelYawState += (yawTarget - modelYawState) * (1f - expf(-dt / tauYaw))
        val shift = wrapPi(modelYawState) - modelYawState
        modelYawState += shift
        yawTarget += shift

        // 头部姿态：
        // 追踪中  世界空间解算指向输入点的朝向，受颈部活动范围截断，以 τ_gaze 平滑追随；
        //        背对摄像机或头-身水平扭角超限时放弃跟随，头部回正到身体朝向。
        // 未追踪  与身体朝向对齐（仅动画摆动），以 τ_recenter 平滑回正。
        val parent = Quat.fromRotationY(modelYawState + frontYaw())
        val blendedHead = targets.rotationAt(joints.head ?: 0)
        val headIndex = joints.head
        val (headTarget, tau) = if (gazeTargetState != GazeTarget.None &&
            headFollow() && headIndex != null
        ) {
            val raw = solveGaze(rig)
            // 背对切断（迟滞）：model_yaw 即相对相机正面的偏航
            //（活相机按方位偏移折算）。
            val facing = abs(wrapPi(modelYawState - rig.yawOffset))
            if (facing > GAZE_OFF_YAW) {
                gazeYawCut = true
            } else if (facing < GAZE_ON_YAW) {
                gazeYawCut = false
            }
            // 过扭放弃（迟滞）：头-身相对水平扭角。
            val twist = abs(wrapPi(raw.x - modelYawState))
            if (twist > GAZE_TWIST_OFF) {
                gazeTwistCut = true
            } else if (twist < GAZE_TWIST_ON) {
                gazeTwistCut = false
            }
            if (gazeYawCut || gazeTwistCut) {
                gaze = Vec2.ZERO
                blendedHead to tauRecenter
            } else {
                val target = Vec2(
                    raw.x.coerceIn(-headRange.x, headRange.x),
                    raw.y.coerceIn(-headRange.y, headRange.y),
                )
                gaze += (target - gaze) * (1f - expf(-dt / tauGaze))
                // 头部局部旋转换入渲染基做注视合成，再换回原始基输出
                val headWorld = viewQuat() *
                    Quat.fromRotationY(gaze.x) *
                    Quat.fromRotationX(gaze.y) *
                    flipQuat(blendedHead)
                flipQuat(parent.inverse() * headWorld) to tauGaze
            }
        } else {
            gaze = Vec2.ZERO
            gazeYawCut = false
            gazeTwistCut = false
            blendedHead to tauRecenter
        }
        if (headIndex != null) {
            headSlerp = headSlerp.slerp(headTarget, 1f - expf(-dt / tau)).normalize()
            setRotation(headIndex, headSlerp)
        }

        // 压扁脉冲。
        squashPhase?.let { phase ->
            val advanced = phase + dt
            squashPhase = if (advanced >= SQUASH_SECONDS) null else advanced
        }
        squash = 1f -
            (squashPhase?.let { squashPulse(it) } ?: 0f) *
            (squashDepth / 100f).coerceIn(0f, 0.3f)

        // 攻击摆臂。
        swingElapsed?.let { elapsed ->
            val advanced = elapsed + dt
            swingElapsed = if (advanced >= SWING_SECONDS) null else advanced
        }
        swingProgress = swingElapsed?.let { (it / SWING_SECONDS).coerceIn(0f, 1f) } ?: 0f
        bodyYaw = if (swingElapsed != null) {
            -sin(sqrt(swingProgress) * (2 * PI).toFloat()) * 0.2f *
                if (swingSide == 0) -1f else 1f
        } else {
            0f
        }

        // 程序化扭转并入躯干局部旋转；攻击摆臂覆写对应臂。
        joints.body?.let { body ->
            setRotation(body, rotationAt(body) * Quat.fromRotationY(bodyYaw))
        }
        if (swingElapsed != null) {
            val side = swingSide
            joints.arms.getOrNull(side)?.let { node ->
                val sign = if (side == 0) -1f else 1f
                val p = swingProgress
                val pi = PI.toFloat()
                // 原版 HumanoidModel 攻击曲线：四次缓动、躯干扭转与侧向翻滚。
                val eased = 1f - (1f - p).let { base ->
                    var acc = 1f
                    repeat(4) { acc *= base }
                    acc
                }
                val strike =
                    sin(eased * pi) * 1.2f + sin(p * pi) * -(gaze.y - 0.7f) * 0.75f
                setRotation(node, rotation(strike, bodyYaw * 3f, -sign * sin(p * pi) * 0.4f))
            }
        }

        // 披风欧拉 z 的保持值（行走轨道的 cape_z 语义）
        joints.cape?.let { cape ->
            capeZ = capeEuler(flipQuat(rotationAt(cape))).y
        }

        // 手动动画对象：时间推进与权重斜坡（一次性播完自动淡出）。
        val manualRate = maxOf(dt / fadeSeconds, 0f)
        for (state in manual) {
            if (state.playing) {
                state.time += (dt * state.speed).coerceIn(0f, 0.05f)
                val dur = maxOf(clipDuration(model.clips[state.clip]), 1e-6f)
                if (state.loop) {
                    state.time %= dur
                } else if (state.time >= dur) {
                    state.time = dur
                    state.targetWeight = 0f
                }
            }
            if (state.weight < state.targetWeight) {
                state.weight = minOf(state.weight + manualRate, state.targetWeight)
            } else if (state.weight > state.targetWeight) {
                state.weight = maxOf(state.weight - manualRate, state.targetWeight)
            }
        }
    }

    /** 手动动画对象槽位（按剪辑索引查找，无则创建）。 */
    internal fun manualSlot(clip: Int): Int {
        manual.indexOfFirst { it.clip == clip }.takeIf { it >= 0 }?.let { return it }
        manual.add(ManualState(clip, 0f, 1f, false, false, 0f, 0f))
        return manual.size - 1
    }

    internal fun manualState(index: Int): ManualState = manual[index]

    /** 经活相机视图基解算指向目标的 yaw/pitch（未按颈部活动范围夹取）。
     * 屏幕模式为"眼睛投影与光标的屏幕差 × 观察距离"；场景模式为
     * "目标投影与眼睛投影的屏幕差 × 目标真实距离"。 */
    internal fun solveGaze(rig: GazeRig): Vec2 {
        val head = joints.head ?: return Vec2.ZERO
        // 眼睛的世界位置：根偏航 ∘ 颈部（头部枢轴，含 bob）+ 相机基准上移。
        // 头部枢轴 = 髋部 12px + 头关节局部 y（静止 12px，含行走 bob）。
        val headPivotY =
            model.nodes[head].restTranslation.y + targets.translations[head * 3 + 1]
        val neck = Mat4.fromRotationY(modelYawState + frontYaw()) *
            Mat4.fromTranslation(Vec3(0f, headPivotY, 0f))
        val viewBasis = viewQuat()
        val eye = neck.transformPoint3(Vec3.ZERO) + viewBasis.mulVec3(Vec3(0f, 3f, 0f))
        val (p, _) = rig.basis.projectView(eye)
        val unit = rig.basis.scale
        val dx: Float
        val dy: Float
        val distance: Float
        when (val target = gazeTargetState) {
            is GazeTarget.Screen -> {
                dx = (target.point.x - p.x) / unit
                dy = (p.y - target.point.y) / unit
                distance = rig.distancePx
            }
            is GazeTarget.Scene -> {
                val (pt, _) = rig.basis.projectView(target.point)
                dx = (pt.x - p.x) / unit
                dy = (p.y - pt.y) / unit
                distance = (target.point - eye).length()
            }
            is GazeTarget.None -> return Vec2.ZERO
        }
        val h = atan2(dx, distance)
        val v = asin(-dy / sqrt(dx * dx + dy * dy + distance * distance))
        return Vec2(h, v)
    }
}
