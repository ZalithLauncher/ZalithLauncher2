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

/** 模型运行时数据：glTF 文档到渲染/姿态层的投影，按内容缓存共享。
 *
 * 内置模型以 GLB 形式嵌入库内；自定义模型加载复用同一份数据结构。
 * 命名约定（模型契约）：
 * - 关节名 Body/Head/Left_Arm/Right_Arm/Left_Leg/Right_Leg/Cape
 *   供程序化姿态（注视/摆臂/压扁/行走）按名查找，缺失则跳过对应效果
 * - 网格节点名以 "_Layer" 结尾的归入外层绘制序（半透明后绘）
 * - 材质名含 "cape"（不分大小写）绑定披风纹理，其余绑定皮肤；
 *   道具模型按材质绑定的内嵌纹理绘制
 * - 动画名 idle（基础待机）、idle_sub_*（随机子动画）、interact（点击反应）
 */

/** glTF 单位 → 模型像素。一个世界单位对应原版模型的 16 像素。 */
internal const val PIXELS_PER_UNIT: Float = 16f

/** 解析后的节点：局部静止 TRS + 树结构。 */
internal class RuntimeNode(
    val name: String?,
    var parent: Int?,
    val children: List<Int>,
    val restTranslation: Vec3,
    val restRotation: Quat,
    val restScale: Vec3,
)

/** 网格语义种类：解析期一次性解析，渲染器只读不猜。 */
internal enum class ItemKind {
    /** 基础网格：玩家语义下纹素被皮肤管线强制不透明，恒走不透明趟 */
    BASE,
    /** 外层网格（节点名 "_Layer" 后缀）：半透明帽层/外层 */
    LAYER,
    /** 披风网格：材质名含 cape（不分大小写） */
    CAPE,
}

/** 绘制项：某节点下的一个网格 primitive，按材质索引解析纹理。 */
internal class DrawItem(
    val node: Int,
    val mesh: Int,
    val primitive: Int,
    /** 材质索引（ModelData.materials 下标） */
    val material: Int,
    /** 网格语义种类（解析期解析一次） */
    val kind: ItemKind,
    /** 包围盒中心（像素，primitive 局部空间） */
    val center: Vec3,
    /** 包围盒尺寸（像素） */
    val extents: Vec3,
)

/** 材质运行时数据：名字供皮肤/披风映射，内嵌纹理供道具模型。 */
internal class MaterialData(
    val name: String?,
    /** 内嵌基色纹理（解码后）；外部引用或未绑定的材质为 null */
    val embedded: Texture?,
)

/** 运行时动画剪辑通道：采样直接复用归一化键，避免每帧重复计算。 */
internal class RuntimeChannel(
    val rotation: List<Quat>,
    /** 与 rotation 键一一对应；键为空时为 null */
    val rotationTimes: Gltf.Times?,
    /** 平移键（像素域），平铺 x3 */
    val translation: FloatArray,
    /** 与 translation 键一一对应；键为空时为 null */
    val translationTimes: Gltf.Times?,
)

/** 运行时动画剪辑：节点索引 → 旋转/平移通道。 */
internal class RuntimeClip(
    val name: String,
    val channels: List<Pair<Int, RuntimeChannel>>,
    /** 加载时计算，避免动画调度和手动剪辑每帧重复扫描全部通道。 */
    val duration: Float,
) {
    companion object {
        internal fun create(
            name: String,
            channels: List<Pair<Int, RuntimeChannel>>,
        ): RuntimeClip {
            var duration = 0f
            for ((_, channel) in channels) {
                // 采样直接复用归一化键，避免每帧重复计算。
                if (channel.rotationTimes != null) {
                    duration = maxOf(duration, channel.rotationTimes.duration(channel.rotation.size))
                }
                if (channel.translationTimes != null) {
                    duration = maxOf(
                        duration,
                        channel.translationTimes.duration(channel.translation.size / 3),
                    )
                }
            }
            return RuntimeClip(name, channels, duration)
        }
    }
}

internal class ModelData internal constructor(
    val nodes: List<RuntimeNode>,
    /** 树先序遍历的绘制序列 */
    val drawList: List<DrawItem>,
    /** 材质表（与 gltf::Material 对齐，供 draw_list 材质索引引用） */
    val materials: List<MaterialData>,
    val clips: List<RuntimeClip>,
    /** 网格几何（与 gltf::Mesh 对齐，供 draw_list 引用；顶点已换算像素） */
    val meshes: List<Gltf.GltfMesh>,
    /**
     * 姿态层驱动的节点（具名关节 ∪ 有动画通道的节点）：
     * 渲染端对驱动节点取姿态值，未驱动节点回退 glTF 静止 TRS。
     */
    val driven: BooleanArray,
    clipIndex: Map<String, Int>,
    jointIndex: Map<String, Int>,
) {
    private val clipIndex: Map<String, Int> = clipIndex
    private val jointIndex: Map<String, Int> = jointIndex

    /** 按名查剪辑。 */
    fun clip(name: String): RuntimeClip? = clipIndex[name]?.let { clips[it] }

    /** 按名查剪辑索引。 */
    fun clipIndexOf(name: String): Int? = clipIndex[name]

    /** 按前缀收集剪辑索引（按文档顺序，保证确定性），供 idle_sub_* 随机子动画。 */
    fun clipsWithPrefix(prefix: String): List<Int> =
        clips.withIndex().filter { it.value.name.startsWith(prefix) }.map { it.index }

    /** 按名查关节节点索引。 */
    fun joint(name: String): Int? = jointIndex[name]

    fun primitive(item: DrawItem): Gltf.GltfPrimitive =
        meshes[item.mesh].primitives[item.primitive]

    companion object {
        internal fun parse(bytes: ByteArray): ModelData {
            val doc = Gltf.parse(bytes)
            val nodes = doc.nodes.map { n ->
                RuntimeNode(
                    name = n.name,
                    parent = null,
                    children = n.children,
                    restTranslation = Vec3(
                        n.translation[0], n.translation[1], n.translation[2],
                    ) * PIXELS_PER_UNIT,
                    restRotation = Quat.fromXYZW(
                        n.rotation[0], n.rotation[1], n.rotation[2], n.rotation[3],
                    ),
                    restScale = Vec3(n.scale[0], n.scale[1], n.scale[2]),
                )
            }
            // 父索引解析：先收集边，避免双可变借用
            val parents = arrayOfNulls<Int?>(nodes.size)
            for ((index, node) in nodes.withIndex()) {
                for (child in node.children) {
                    if (child >= parents.size) {
                        throw IllegalArgumentException(
                            "node $child out of bounds (parent $index)"
                        )
                    }
                    if (parents[child] != null) {
                        throw IllegalArgumentException("node $child has multiple parents")
                    }
                    parents[child] = index
                }
            }
            for ((node, parent) in nodes.zip(parents)) {
                node.parent = parent
            }

            // 网格顶点换算到像素域（draw_list 的包围盒与渲染均依赖）
            val meshes = doc.meshes.map { mesh ->
                Gltf.GltfMesh(mesh.primitives.map { prim ->
                    Gltf.GltfPrimitive(
                        positions = FloatArray(prim.positions.size) {
                            prim.positions[it] * PIXELS_PER_UNIT
                        },
                        normals = prim.normals,
                        uvs = prim.uvs,
                        indices = prim.indices,
                        material = prim.material,
                    )
                })
            }

            // 材质表：解码内嵌基色纹理；外部引用留给皮肤/披风运行时替换
            val materials = doc.materials.map { material ->
                val embedded: Texture? = material.baseColorTexture
                    ?.let { doc.textures.getOrNull(it) }
                    ?.let { doc.images.getOrNull(it) }
                    ?.let { source ->
                        (source as? Gltf.ImageSource.Data)?.let { data ->
                            Texture.decodeAny(data.bytes)
                        }
                    }
                MaterialData(material.name, embedded)
            }

            // 名字索引
            val jointIndex = HashMap<String, Int>()
            for ((index, node) in nodes.withIndex()) {
                node.name?.let { jointIndex[it] = index }
            }

            // 绘制序：从根先序遍历（与 glTF 场景顺序一致）
            val drawList = ArrayList<DrawItem>()
            val stack = ArrayDeque<Int>()
            for (root in doc.roots.reversed()) {
                stack.addLast(root)
            }
            while (stack.isNotEmpty()) {
                val node = stack.removeLast()
                val meshIndex = doc.nodes.getOrNull(node)?.mesh
                if (meshIndex != null) {
                    val primitives = meshes[meshIndex].primitives
                    for ((primitiveIndex, prim) in primitives.withIndex()) {
                        val kind = when {
                            nodes[node].name?.endsWith("_Layer") == true -> ItemKind.LAYER
                            materialIsCape(doc.materials.getOrNull(prim.material)?.name) -> ItemKind.CAPE
                            else -> ItemKind.BASE
                        }
                        // 顶点已换算像素：包围盒中心/尺寸供排序与调试
                        var min = Vec3.splat(Float.MAX_VALUE)
                        var max = Vec3.splat(-Float.MAX_VALUE)
                        for (i in prim.positions.indices step 3) {
                            val v = Vec3(prim.positions[i], prim.positions[i + 1], prim.positions[i + 2])
                            min = min.min(v)
                            max = max.max(v)
                        }
                        val extents = max - min
                        drawList.add(
                            DrawItem(
                                node = node,
                                mesh = meshIndex,
                                primitive = primitiveIndex,
                                material = prim.material,
                                kind = kind,
                                center = (min + max) * 0.5f,
                                extents = extents,
                            )
                        )
                    }
                }
                for (child in nodes[node].children.reversed()) {
                    stack.addLast(child)
                }
            }

            val clips = ArrayList<RuntimeClip>()
            val clipIndex = HashMap<String, Int>()
            for (clip in doc.animations) {
                val channels = clip.channels.map { c ->
                    c.node to RuntimeChannel(
                        rotation = c.rotationKeys.toList().chunked(4).map { k ->
                            Quat.fromXYZW(k[0], k[1], k[2], k[3]).normalize()
                        },
                        rotationTimes = c.rotationTimes,
                        // 平移键换算到像素域（旋转为无量纲四元数，不动）
                        translation = FloatArray(c.translationKeys.size) {
                            c.translationKeys[it] * PIXELS_PER_UNIT
                        },
                        translationTimes = c.translationTimes,
                    )
                }
                clipIndex[clip.name] = clips.size
                clips.add(RuntimeClip.create(clip.name, channels))
            }

            // 驱动节点 = 契约名关节 ∪ 任意剪辑通道的目标节点
            val driven = BooleanArray(nodes.size)
            for (name in arrayOf(
                "Body", "Head", "Left_Arm", "Right_Arm", "Left_Leg", "Right_Leg", "Cape",
            )) {
                jointIndex[name]?.let { driven[it] = true }
            }
            for (clip in doc.animations) {
                for (channel in clip.channels) {
                    if (channel.node < driven.size) {
                        driven[channel.node] = true
                    }
                }
            }

            return ModelData(nodes, drawList, materials, clips, meshes, driven, clipIndex, jointIndex)
        }
    }
}

/** 材质名含 "cape"（不分大小写）判定披风绑定。 */
internal fun materialIsCape(name: String?): Boolean =
    name?.contains("cape", ignoreCase = true) == true

/** 按内容键控的模型解析缓存：同一 GLB 的所有实例共享一份解析数据。 */
internal object ModelCache {
    private class Key(val bytes: ByteArray, val decoder: ImageDecoder?) {
        override fun equals(other: Any?): Boolean =
            other is Key && bytes.contentEquals(other.bytes) && decoder === other.decoder

        override fun hashCode(): Int = bytes.contentHashCode() * 31 + (decoder?.hashCode() ?: 0)
    }

    private val cache = HashMap<Key, ModelData>()

    /** 解析模型字节（GLB），按内容缓存共享。数据非法时抛 [IllegalArgumentException]。 */
    @Synchronized
    fun cached(bytes: ByteArray): ModelData {
        val key = Key(bytes, PetEngine.decoder)
        cache[key]?.let { return it }
        val data = ModelData.parse(bytes)
        cache[key] = data
        return data
    }

    private val builtinClassic: ByteArray by lazy { readBuiltin("classic-player.glb") }
    private val builtinSlim: ByteArray by lazy { readBuiltin("slim-player.glb") }

    private fun readBuiltin(name: String): ByteArray {
        val stream = ModelCache::class.java.getResourceAsStream("/com/movtery/petlib/model/$name")
            ?: throw IllegalStateException("Builtin model asset is missing: $name")
        return stream.use { it.readBytes() }
    }

    /** 取内置模型数据（首次调用解析，其后共享）。 */
    fun builtinData(arm: ArmModel): ModelData = when (arm) {
        ArmModel.Classic -> cached(builtinClassic)
        ArmModel.Slim -> cached(builtinSlim)
    }
}
