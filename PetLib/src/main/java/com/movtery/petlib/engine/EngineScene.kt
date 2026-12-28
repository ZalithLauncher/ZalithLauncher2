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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan


/** 场景相机投影模式。 */
sealed class CameraMode {
    /** 正交：`zoom` 为屏宽覆盖的世界单位数（1 单位 = 1 方块） */
    data class Ortho(val zoom: Float) : CameraMode()

    /** 透视：`fov` 为垂直视场角（度） */
    data class Perspective(val fov: Float) : CameraMode()
}

/** 场景相机：绕注视目标的轨道参数。 */
data class SceneCamera(
    /** 注视目标（世界坐标） */
    val target: Vec3 = Vec3(0f, 15f / 16f, 0f),
    /** 方位角（度）：0 = 从 +Z 看向原点，向 +X 增大 */
    val azimuth: Float = 23.19859f,
    /** 仰角（度，向上为正） */
    val elevation: Float = 16.83836f,
    /** 相机距离（世界单位；正交下不影响取景，仅影响透视深度语义） */
    val distance: Float = 5f,
    val mode: CameraMode = CameraMode.Ortho(44f / 16f),
) {
    /** 投影视图基（顶点为模型像素单位）。 */
    internal fun basis(width: Float, height: Float): ViewBasis {
        val az = azimuth.toRadiansF()
        val el = elevation.toRadiansF()
        val dir = Vec3(sin(az) * cos(el), sin(el), cos(az) * cos(el))
        val right = Vec3.Y.cross(dir).normalize()
        val up = dir.cross(right)
        val origin = target * PIXELS_PER_UNIT
        val distance = distance * PIXELS_PER_UNIT
        return when (val m = mode) {
            is CameraMode.Ortho -> {
                val scale = (width / maxOf(m.zoom, 1e-3f)) / PIXELS_PER_UNIT
                ViewBasis.ortho(right, up, dir, origin, scale, width, height)
            }
            is CameraMode.Perspective -> {
                // 焦距：垂直 FOV 折算为屏幕像素（rel/w 为无量纲角比例）
                val focal = (height * 0.5f) / tan(m.fov.toRadiansF() * 0.5f)
                ViewBasis.perspective(right, up, dir, origin, focal, distance, width, height)
            }
        }
    }
}

/** 实例句柄：scene.add 返回，从 0 起单调递增，remove 后不复用。 */
internal typealias InstanceId = Int

/** 可加入场景、独立变换并播放 GLB 剪辑的模型实例。 */
class EngineModel internal constructor(
    internal val data: ModelData,
    internal val skeleton: Skeleton,
    /** 材质索引 → 纹理（玩家语义下由皮肤/披风映射，道具语义下为内嵌纹理） */
    internal var textures: List<Texture?>,
    /** 玩家皮肤纹理；null 表示使用模型内嵌纹理的道具 */
    internal var skinTexture: Texture?,
    private var cape: Texture?,
    internal var position: Vec3,
    internal var rotation: Vec3,
    internal var scale: Float,
    internal var outerLayer: Boolean,
) {
    companion object {
        /** 加载自定义 GLB（道具模式：材质须携带可解析的内嵌纹理）。 */
        fun fromGlb(bytes: ByteArray): EngineModel =
            build(ModelCache.cached(bytes), null)

        /** 加载自定义 GLB 并绑定玩家皮肤（材质名映射皮肤/披风）。 */
        fun fromGlbWithSkin(bytes: ByteArray, skinBytes: ByteArray, arm: ArmModel?): EngineModel {
            val skin = Skin.load(skinBytes, arm)
            return build(ModelCache.cached(bytes), skin)
        }

        /** 内置 classic/slim 玩家模型 + 皮肤（GLB 与 PetModel 共享同一份解析缓存）。 */
        fun builtinPlayer(skinBytes: ByteArray, arm: ArmModel?): EngineModel {
            val skin = Skin.load(skinBytes, arm)
            // 与 PetModel 相同约定：legacy 皮肤按经典臂型
            val modelArm = if (skin.legacy) ArmModel.Classic else skin.arm
            return build(ModelCache.builtinData(modelArm), skin)
        }

        private fun build(data: ModelData, skin: Skin?): EngineModel {
            val skinTexture = skin?.texture
            val textures: List<Texture?> = if (skinTexture != null) {
                playerTextures(data, skinTexture, null)
            } else {
                data.materials.map { material ->
                    material.embedded ?: throw IllegalArgumentException(
                        "material ${material.name ?: "?"} lacks a decodable embedded texture " +
                            "(external image references are unsupported)"
                    )
                }
            }
            return EngineModel(
                data = data,
                skeleton = Skeleton(data),
                textures = textures,
                skinTexture = skinTexture,
                cape = null,
                position = Vec3.ZERO,
                rotation = Vec3.ZERO,
                scale = 1f,
                outerLayer = true,
            )
        }
    }

    /** 按材质名覆盖纹理（PNG）。 */
    fun setTexture(material: String, bytes: ByteArray) {
        val index = data.materials.indexOfFirst { it.name == material }
        if (index < 0) {
            throw IllegalArgumentException("material \"$material\" not found")
        }
        textures = textures.toMutableList().also { it[index] = Texture.decode(bytes) }
    }

    /** 绑定玩家皮肤（道具模型由此切换为玩家语义，材质名映射皮肤/披风）。 */
    fun setSkin(bytes: ByteArray, arm: ArmModel?) {
        val skin = Skin.load(bytes, arm)
        val texture = skin.texture
        textures = playerTextures(data, texture, cape)
        skinTexture = texture
    }

    /** 替换披风，null 移除。 */
    fun setCape(bytes: ByteArray?) {
        cape = bytes?.let { loadCape(it) }
        skinTexture?.let { skin ->
            textures = playerTextures(data, skin, cape)
        }
    }

    /** 位置（场景单位，1 单位 = 1 方块；模型根原点落到该位置）。 */
    fun setPosition(x: Float, y: Float, z: Float) {
        position = Vec3(x, y, z)
    }

    /** 注视目标：屏幕像素（随活相机逐帧反投影，看光标语义）。 */
    fun setGazeScreen(target: Vec2?) {
        skeleton.setGazeTarget(target)
    }

    /** 注视目标：场景空间固定点（模型互看）。坐标为模型像素域（世界 × 16）。 */
    fun setGazeScene(target: Vec3?) {
        skeleton.setGazeScene(target)
    }

    /** 欧拉旋转（度，pitch/yaw/roll）。 */
    fun setRotationDegrees(pitch: Float, yaw: Float, roll: Float) {
        rotation = Vec3(
            pitch.toRadiansF(),
            yaw.toRadiansF(),
            roll.toRadiansF(),
        )
    }

    /** 均匀缩放。 */
    fun setScale(scale: Float) {
        this.scale = maxOf(scale, 0.001f)
    }

    /** 外层（半透明帽层）显隐。 */
    fun setOuterLayer(enabled: Boolean) {
        outerLayer = enabled
    }

    /** 剪辑名列表（文档序）。 */
    fun clipNames(): List<String> = data.clips.map { it.name }

    /** 取出动画对象（剪辑不存在时返回 null）。 */
    fun animation(name: String): Animation? {
        val clip = data.clipIndexOf(name) ?: return null
        val index = skeleton.manualSlot(clip)
        return Animation(skeleton, index)
    }
}

/** 实例变换矩阵：网格顶点已是模型像素单位，位移换算 ×16 后
 * 位移 × 旋转（pitch/yaw/roll，弧度）× 均匀缩放。 */
internal fun instanceMatrix(position: Vec3, rotationRad: Vec3, scale: Float): Mat4 {
    val rotation =
        Quat.fromRotationY(rotationRad.y) *
            Quat.fromRotationX(rotationRad.x) *
            Quat.fromRotationZ(rotationRad.z)
    return Mat4.fromTranslation(position * PIXELS_PER_UNIT) *
        Mat4.fromQuat(rotation) *
        Mat4.fromScale(Vec3.splat(scale))
}

/** 场景：多模型容器与共享渲染设置。
 * 世界单位 = glTF 单位（1 单位 = 1 方块 = 16 模型像素），Y 向上，
 * 模型根原点落到实例位置。光照与超采样为场景级；外层显隐为模型级。
 * 线程契约与输出语义同 PetModel：非线程安全，须由控制器渲染线程
 * 串行调用；渲染输出为预乘 RGBA。 */
class Scene {
    /** push-only 空洞表：remove 置 null 留洞，id 永不复用。 */
    private val models = ArrayList<EngineModel?>()
    private var camera: SceneCamera = SceneCamera()
    private var lightingParams: LightingParams = LightingParams()
    private val lighting: Lighting = Lighting(LightingParams())
    private var superSample: Float = 2f
    private var frame: Frame = Frame(1, 1, withInstances = true)
    /** 跨帧复用的三角形组装缓冲与纹理表。 */
    private val scratch = CollectScratch()
    private val tris = ArrayList<Tri>()
    private val table = ArrayList<Texture>()

    /** 载入模型实例，返回实例句柄（单调递增，remove 后不复用）。 */
    fun add(model: EngineModel): InstanceId {
        models.add(model)
        return models.size - 1
    }

    /** 移除实例（槽位置 null 留洞，句柄永不复用）。 */
    fun remove(id: InstanceId): EngineModel? = models.getOrNull(id)?.also { models[id] = null }

    fun model(id: InstanceId): EngineModel? = models.getOrNull(id)

    /** 存活实例数（不含已移除的空洞）。 */
    fun instanceCount(): Int = models.count { it != null }

    fun setCamera(camera: SceneCamera) {
        this.camera = camera
    }

    fun setLighting(params: LightingParams) {
        lightingParams = params
    }

    /** 超采样系数（0.5..=2.0，默认 2.0）。1.0 以下为最近邻放大，无抗锯齿。 */
    fun setSuperSample(value: Float) {
        superSample = value.coerceIn(0.5f, 2f)
    }

    /** 渲染一帧到 `out`（预乘 RGBA，长度须为 width*height*4）。
     * 场景内每个模型的姿态由 `dt` 逐帧推进。 */
    fun render(width: Int, height: Int, dt: Float, out: ByteArray) {
        if (out.size != width * height * 4) {
            throw IllegalArgumentException(
                "Output buffer must be ${width}x${height}x4 bytes, got ${out.size}."
            )
        }
        if (width == 0 || height == 0) return
        lighting.prepare(lightingParams)
        val fw = maxOf(roundHalfAway(width * superSample).toInt(), 1)
        val fh = maxOf(roundHalfAway(height * superSample).toInt(), 1)
        if (frame.width != fw || frame.height != fh) {
            frame = Frame(fw, fh, withInstances = true)
        }
        val view = camera.basis(width.toFloat(), height.toFloat())

        tris.clear()
        table.clear()
        val rig = GazeRig.fromView(camera, view)
        for ((index, model) in models.withIndex()) {
            model ?: continue
            model.skeleton.updateWithRig(rig, dt)
            val params = SceneParams(
                data = model.data,
                textures = model.textures,
                outerLayer = model.outerLayer,
                semantics = if (model.skinTexture != null) {
                    ModelSemantics.PLAYER
                } else {
                    ModelSemantics.PROP
                },
            )
            collectTrisView(
                model.skeleton,
                params,
                lighting,
                view,
                instanceMatrix(model.position, model.rotation, model.scale),
                index + 1,
                scratch,
                table,
                tris,
            )
        }
        frame.drawCollected(tris, table, lighting, pick = true)
        frame.presentInto(out, width, height)
    }

    /** 归一化坐标 (0..1) 的像素级拾取，返回命中实例；未命中返回 null。 */
    fun hitTest(x: Float, y: Float): InstanceId? {
        // 归一化半开区间 [0, 1)
        if (x < 0f || x >= 1f || y < 0f || y >= 1f) return null
        val px = (x * frame.width).toInt().coerceAtMost(frame.width - 1)
        val py = (y * frame.height).toInt().coerceAtMost(frame.height - 1)
        val id = frame.instances[py * frame.width + px]
        return if (id == 0) null else id - 1
    }
}
