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
import kotlin.math.pow


/** GPU 渲染后端抽象：引擎保持平台无关，Android 侧注入 GLES3 实现。
 * `render` 返回 null 表示成功，否则为错误消息。 */
internal interface GlRenderer {
    fun render(
        skeleton: Skeleton,
        textures: List<Texture?>,
        light: Lighting,
        outerLayer: Boolean,
        width: Int,
        height: Int,
        cameraDistance: Float,
        cameraTargetYOffset: Float,
        superSample: Float,
        nameTag: Texture?,
    ): String?

    /** 显式释放 GL 对象；之后 GPU 渲染会重新懒初始化。 */
    fun release()
}

/** GPU 渲染后端工厂；null 表示本环境无 GPU 路径。 */
internal fun interface GlRendererFactory {
    fun create(): GlRenderer?
}

/// 为 NameTag 让位的取景下移目标（模型像素）
private const val NAME_TAG_CLEARANCE_PX: Float = 5f
/// 让位下移/回移的过渡时长（秒）
private const val NAME_TAG_CLEARANCE_DURATION: Float = 0.5f
/// 单帧推进过渡的最大时间（秒）；帧循环停顿恢复后不放大步进，过渡宁愿延长也不跳变
private const val NAME_TAG_CLEARANCE_MAX_DT: Float = 1f / 30f

// 点击命中图宽度上限（像素）：GPU 路径点击时按此宽度离屏重渲命中图。
private const val HIT_MAP_MAX_WIDTH = 128

/** easeInOutCubic 缓动：输入归一化时间，输出归一化进度；峰值斜率 1.5，步进更均匀。 */
internal fun easeInOutCubic(t: Float): Float {
    val t = t.coerceIn(0f, 1f)
    return if (t < 0.5f) {
        4f * t * t * t
    } else {
        1f - (-2f * t + 2f).pow(3) / 2f
    }
}

/** 为 NameTag 让位的取景下移过渡状态；渲染只消费 `current`。 */
internal class NameTagClearance {
    /** 当前偏移（模型像素） */
    var current: Float = 0f
    /** 本次过渡起点；反向切换时从当前值起跳保证连续 */
    var from: Float = 0f
    /** 本次过渡目标 */
    var to: Float = 0f
    /** 本次过渡已进行时间（秒） */
    var elapsed: Float = NAME_TAG_CLEARANCE_DURATION
}

/** 动画对象：模型内置剪辑的播放控制，并行权重混合的独立层。
 * 常规名（idle、idle_sub_*、interact）的自动调度仍在底层运行。 */
class Animation internal constructor(
    private val skeleton: Skeleton,
    private val index: Int,
) {
    /** 播放（暂停中则继续，已播完则从头）。一次性剪辑播完自动淡出。 */
    fun play(speed: Float) {
        val state = skeleton.manualState(index)
        val dur = maxOf(clipDuration(skeleton.model.clips[state.clip]), 1e-6f)
        if (!state.playing && state.time >= dur) {
            state.time = 0f
        }
        state.playing = true
        state.speed = maxOf(speed, 0f)
        state.targetWeight = 1f
    }

    /** 暂停（保留时间与权重）。 */
    fun pause() {
        skeleton.manualState(index).playing = false
    }

    /** 停止（时间归零，权重淡出）。 */
    fun stop() {
        val state = skeleton.manualState(index)
        state.playing = false
        state.time = 0f
        state.targetWeight = 0f
    }

    fun setSpeed(speed: Float) {
        skeleton.manualState(index).speed = maxOf(speed, 0f)
    }

    fun setLoop(loop: Boolean) {
        skeleton.manualState(index).loop = loop
    }

    /** 混合权重（0..=1，默认 1）。 */
    fun setWeight(weight: Float) {
        skeleton.manualState(index).targetWeight = weight.coerceIn(0f, 1f)
    }

    fun isPlaying(): Boolean = skeleton.manualState(index).playing
}

/** 玩家语义材质表：cape 名材质 → 披风（无则不绘），其余 → 皮肤。 */
internal fun playerTextures(
    data: ModelData,
    skin: Texture,
    cape: Texture?,
): List<Texture?> =
    data.materials.map { material ->
        if (materialIsCape(material.name)) cape else skin
    }

/** 调试用部件变换快照。 */
class PartTransformInfo(
    val kind: String,
    val size: FloatArray,
    val matrix: FloatArray,
)

/** 单人物预览模型：姿态 + CPU/GPU 渲染 + 拾取的完整入口。
 *
 * 线程契约：实例非线程安全，所有方法须由创建它的控制器渲染线程
 * 串行调用（PetController 经 post 保证）。渲染输出为预乘 RGBA
 * （Android Bitmap 原生格式），几何单位为模型像素
 * （1 世界单位 = 16 模型像素）。
 * 数据错误（皮肤/纹理/参数非法）以 IllegalArgumentException 抛出；
 * GPU 后端错误经渲染接口返回错误串。 */
class PetModel internal constructor(skinBytes: ByteArray, arm: ArmModel?) {
    private var skin: Skin = Skin.load(skinBytes, arm)
    private var skinTexture: Texture = skin.texture
    private var cape: Texture? = null
    private var nameTag: Texture? = null
    /** NameTag 叠加前的人物 alpha，避免公告板参与命中测试。 */
    private var hitAlpha: ByteArray = ByteArray(0)
    /** 材质索引对应的纹理；仅在皮肤、披风或臂型变化时重建。 */
    internal var textures: List<Texture?>
    val lighting: Lighting = Lighting(LightingParams())
    private var lightingParams: LightingParams = LightingParams()
    internal val skeleton: Skeleton
    internal var frame: Frame
    internal var outerLayer: Boolean = true
    private var superSample: Float = 2f
    /** 旧固定机位的相对距离；1 为原始取景 */
    internal var cameraDistance: Float = 1f
    /** 为 NameTag 让位的取景竖直下移过渡状态，渲染读取 current */
    internal val nameTagClearance: NameTagClearance = NameTagClearance()
    private var glRenderer: GlRenderer? = null
    private var glActive: Boolean = false
    /** 点击命中图复用缓冲（渲染线程独占） */
    private var hitBuffer: ByteArray = ByteArray(0)
    private var glOutputWidth: Int = 0
    private var glOutputHeight: Int = 0

    init {
        // legacy 皮肤按原版约定使用经典臂型
        val modelArm = if (skin.legacy) ArmModel.Classic else skin.arm
        val data = ModelCache.builtinData(modelArm)
        skeleton = Skeleton(data)
        textures = playerTextures(data, skinTexture, null)
        frame = Frame(1, 1, withInstances = false)
    }

    /** 替换皮肤。`arm` 为 null 时按纹理自动检测臂型。 */
    fun setSkin(bytes: ByteArray, arm: ArmModel?) {
        skin = Skin.load(bytes, arm)
        skinTexture = skin.texture
        val modelArm = if (skin.legacy) ArmModel.Classic else skin.arm
        skeleton.model = ModelCache.builtinData(modelArm)
        textures = playerTextures(skeleton.model, skinTexture, cape)
    }

    /** 以固定种子重置待机调度，供确定性回放。 */
    fun seedIdle(seed: Long) {
        skeleton.seedIdle(seed)
    }

    /** 替换披风，null 移除。 */
    fun setCape(bytes: ByteArray?) {
        cape = bytes?.let { loadCape(it) }
        textures = playerTextures(skeleton.model, skinTexture, cape)
    }

    /** 设置预合成的 NameTag PNG；null 清除。纹理所含 RGBA 不得预乘。 */
    fun setNameTag(bytes: ByteArray?) {
        val texture = bytes?.let { Texture.decode(it) }
        if (texture != null && (texture.width == 0 || texture.height == 0)) {
            throw IllegalArgumentException("NameTag texture dimensions must be positive.")
        }
        nameTag = texture
        hitAlpha = ByteArray(0)
    }

    fun setLighting(params: LightingParams) {
        lightingParams = params
    }

    /** 超采样系数（0.5..=2.0，默认 2.0）。1.0 以下为最近邻放大，无抗锯齿。 */
    fun setSuperSample(value: Float) {
        superSample = value.coerceIn(0.5f, 2f)
    }

    /** 旧固定机位的相对距离：1 为原始取景，值越大模型越小。 */
    fun setCameraDistance(value: Float) {
        cameraDistance = maxOf(value, 1e-3f)
    }

    /** 开启或关闭为 NameTag 让位的取景下移（正值画面整体下移）；过渡由内部按帧平滑推进，
     * 反向切换时从当前值起跳保证连续。 */
    fun setNameTagClearance(enabled: Boolean) {
        val to = if (enabled) NAME_TAG_CLEARANCE_PX else 0f
        if (nameTagClearance.to == to) {
            // 目标未变，保留进行中的过渡
            return
        }
        nameTagClearance.from = nameTagClearance.current
        nameTagClearance.to = to
        nameTagClearance.elapsed = 0f
    }

    /** 按帧间隔推进 NameTag 让位过渡；渲染入口统一调用。 */
    internal fun advanceNameTagClearance(dt: Float) {
        val shift = nameTagClearance
        if (shift.current == shift.to) return
        val dt = dt.coerceIn(0f, NAME_TAG_CLEARANCE_MAX_DT)
        shift.elapsed = (shift.elapsed + dt).coerceAtMost(NAME_TAG_CLEARANCE_DURATION)
        val progress = shift.elapsed / NAME_TAG_CLEARANCE_DURATION
        shift.current = shift.from + (shift.to - shift.from) * easeInOutCubic(progress)
    }

    fun setOuterLayer(enabled: Boolean) {
        outerLayer = enabled
    }

    /** 姿态平滑时间常数（秒）：注视 / 偏航 / 动画切换 / 回正。 */
    fun setTau(gaze: Float, yaw: Float, anim: Float, recenter: Float) {
        skeleton.tauGaze = maxOf(gaze, 0.001f)
        skeleton.tauYaw = maxOf(yaw, 0.001f)
        skeleton.fadeSeconds = maxOf(anim, 0.001f)
        skeleton.tauRecenter = maxOf(recenter, 0.001f)
    }

    /** 注视夹角限制（度，水平 / 垂直）。 */
    fun setHeadRange(xDegrees: Float, yDegrees: Float) {
        skeleton.headRange = Vec2(
            xDegrees.coerceIn(0f, 85f).toRadiansF(),
            yDegrees.coerceIn(0f, 85f).toRadiansF(),
        )
    }

    /** 压扁深度百分比（0..=30，默认 5）。 */
    fun setSquashDepth(percent: Float) {
        skeleton.squashDepth = percent.coerceIn(0f, 30f)
    }

    /** 注视目标（视图像素坐标）。null 表示回正。 */
    fun setGaze(target: Vec2?) {
        skeleton.setGazeTarget(target)
    }

    fun setModelYaw(yaw: Float) {
        skeleton.setYawTarget(yaw)
    }

    fun modelYaw(): Float = skeleton.modelYaw()

    /** 播放循环动画。`headFollow` 控制播放期间头部是否追随注视。 */
    fun playAnimation(id: PetAnimation, speed: Float, headFollow: Boolean) {
        skeleton.playAnimation(id, speed, headFollow)
    }

    fun stopAnimation() {
        skeleton.stopAnimation()
    }

    /** 剪辑名列表（文档序）。 */
    fun clipNames(): List<String> = skeleton.model.clips.map { it.name }

    /** 取出动画对象（剪辑不存在时返回 null）。 */
    fun animation(name: String): Animation? {
        val clip = skeleton.model.clipIndexOf(name) ?: return null
        val index = skeleton.manualSlot(clip)
        return Animation(skeleton, index)
    }

    /** 点按压扁。 */
    fun squashTap(now: Float) {
        skeleton.squashTap(now)
    }

    /** 点击反应动画。 */
    fun playInteract() {
        skeleton.playInteract()
    }

    /** 攻击摆臂。 */
    fun playSwing(now: Float) {
        skeleton.click(now)
    }

    /** 渲染一帧到 `out`（预乘 RGBA，长度须为 width*height*4）。
     * 内部计时全部由帧间隔 `dt` 驱动；`now` 仅为兼容保留。 */
    fun render(width: Int, height: Int, now: Float, dt: Float, out: ByteArray) {
        try {
            renderImpl(width, height, dt, out)
            glActive = false
        } catch (error: IllegalArgumentException) {
            throw error
        }
    }

    /** 以固定帧间隔离屏热身并输出最后一帧；默认不包含 NameTag。 */
    fun renderStill(width: Int, height: Int, warmupFrames: Int, frameDt: Float, out: ByteArray) {
        renderStillWithNameTag(width, height, warmupFrames, frameDt, false, out)
    }

    /** 固定 dt 离屏出图，可选择叠加当前 NameTag。 */
    fun renderStillWithNameTag(
        width: Int,
        height: Int,
        warmupFrames: Int,
        frameDt: Float,
        includeNameTag: Boolean,
        out: ByteArray,
    ) {
        val saved = if (includeNameTag) null else nameTag
        if (!includeNameTag) {
            nameTag = null
        }
        try {
            val dt = frameDt.coerceAtLeast(0f)
            val frames = maxOf(warmupFrames, 1)
            for (frame in 0 until frames) {
                val stepDt = if (frames == 1 && warmupFrames == 0) 0f else dt
                render(width, height, frame * dt, stepDt, out)
            }
        } finally {
            if (!includeNameTag) {
                nameTag = saved
            }
        }
    }

    private fun renderImpl(width: Int, height: Int, dt: Float, out: ByteArray) {
        if (out.size != width * height * 4) {
            throw IllegalArgumentException(
                "Output buffer must be ${width}x${height}x4 bytes, got ${out.size}."
            )
        }
        if (width == 0 || height == 0) return
        val view = Vec2(width.toFloat(), height.toFloat())
        advanceNameTagClearance(dt)
        val cameraDistance = cameraDistance
        skeleton.updateWithRig(
            GazeRig.legacyWithCamera(view, cameraDistance, nameTagClearance.current),
            dt,
        )
        lighting.prepare(lightingParams)
        val fw = maxOf(roundHalfAway(width * superSample).toInt(), 1)
        val fh = maxOf(roundHalfAway(height * superSample).toInt(), 1)
        if (frame.width != fw || frame.height != fh) {
            frame = Frame(fw, fh, withInstances = false)
        }
        val scene = SceneParams(
            data = skeleton.model,
            textures = textures,
            outerLayer = outerLayer,
            semantics = ModelSemantics.PLAYER,
        )
        frame.drawScene(skeleton, scene, lighting, cameraDistance, nameTagClearance.current)
        val tag = nameTag
        if (tag != null) {
            // NameTag 叠加前的人物 alpha，避免公告板参与命中测试
            hitAlpha = ByteArray(frame.width * frame.height)
            for (pixel in 0 until frame.width * frame.height) {
                hitAlpha[pixel] = frame.pixels[pixel * 4 + 3]
            }
            frame.drawNameTag(
                skeleton, tag, outerLayer, lighting, cameraDistance, nameTagClearance.current,
            )
        } else {
            hitAlpha = ByteArray(0)
        }
        frame.presentInto(out, width, height)
    }

    /** 在当前 EGL 上下文渲染到默认 framebuffer。 */
    fun renderGl(width: Int, height: Int, dt: Float): String? {
        glActive = false
        if (width == 0 || height == 0) {
            return "OpenGL output dimensions must be positive."
        }
        val view = Vec2(width.toFloat(), height.toFloat())
        advanceNameTagClearance(dt)
        val cameraDistance = cameraDistance
        skeleton.updateWithRig(
            GazeRig.legacyWithCamera(view, cameraDistance, nameTagClearance.current),
            dt,
        )
        lighting.prepare(lightingParams)
        var renderer = glRenderer
        if (renderer == null) {
            renderer = PetEngine.glRendererFactory?.create() ?: return "GPU renderer unavailable."
            glRenderer = renderer
        }
        val error = renderer.render(
            skeleton, textures, lighting, outerLayer, width, height,
            cameraDistance, nameTagClearance.current, superSample, nameTag,
        )
        if (error != null) return error
        glOutputWidth = width
        glOutputHeight = height
        glActive = true
        return null
    }

    /** 显式释放 GL 对象；之后 GPU 渲染会重新懒初始化。 */
    fun releaseGl() {
        glActive = false
        glOutputWidth = 0
        glOutputHeight = 0
        glRenderer?.release()
        glRenderer = null
    }

    /** GPU 帧仅在点击时生成同姿态 CPU 命中图，不推进动画时间（dt = 0）。
     * 命中图按低分辨率离屏渲染并复用缓冲：归一化命中坐标与分辨率无关，
     * 低分辨率命中判定与全分辨率一致，且单次渲染仅毫秒级，不会阻塞渲染线程。 */
    fun hitTestCurrent(x: Float, y: Float): Boolean {
        if (!glActive) return hitTest(x, y)
        // 归一化半开区间 [0, 1)
        if (x < 0f || x >= 1f || y < 0f || y >= 1f) return false
        val width = glOutputWidth
        val height = glOutputHeight
        if (width <= 0 || height <= 0) return false
        val (w, h) = hitMapSize(width, height)
        val needed = w * h * 4
        if (hitBuffer.size != needed) {
            hitBuffer = ByteArray(needed)
        }
        try {
            renderImpl(w, h, 0f, hitBuffer)
        } catch (_: IllegalArgumentException) {
            return false
        }
        return hitTest(x, y)
    }

    /** 命中图尺寸：保持纵横比，宽度截断到上限，最小 1。 */
    internal fun hitMapSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = minOf(1f, HIT_MAP_MAX_WIDTH.toFloat() / width)
        return maxOf((width * scale).toInt(), 1) to maxOf((height * scale).toInt(), 1)
    }

    /** 归一化坐标 (0..1) 的不透明命中测试，供点按判定。 */
    fun hitTest(x: Float, y: Float): Boolean {
        // 归一化半开区间 [0, 1)
        if (x < 0f || x >= 1f || y < 0f || y >= 1f) return false
        val px = (x * frame.width).toInt().coerceAtMost(frame.width - 1)
        val py = (y * frame.height).toInt().coerceAtMost(frame.height - 1)
        val pixel = py * frame.width + px
        return if (hitAlpha.size == frame.width * frame.height) {
            hitAlpha[pixel].toInt() and 0xFF != 0
        } else {
            frame.pixels[pixel * 4 + 3].toInt() and 0xFF != 0
        }
    }

    /** 调试：当前帧各部件的种类（"skin"/"cape"）、尺寸与列主序变换矩阵。 */
    fun debugPartTransforms(): List<PartTransformInfo> {
        val scene = SceneParams(skeleton.model, textures, outerLayer, ModelSemantics.PLAYER)
        return partTransforms(skeleton, scene).map { p ->
            PartTransformInfo(p.kind, p.size, p.matrix)
        }
    }

    /** 测试探针：当前帧三角形数量（累积检测）。 */
    internal fun debugTriCount(): Int = frame.triCount()

    companion object {
        /** 创建模型。皮肤非法或解析失败时抛 [IllegalArgumentException]。 */
        fun create(skinBytes: ByteArray, arm: ArmModel?): PetModel =
            PetModel(skinBytes, arm)
    }
}
