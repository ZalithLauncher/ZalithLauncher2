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

/** 视图基：世界坐标 → 屏幕坐标的投影参数（见 ViewBasis.kt）。 */

/** 无纹理槽位哨兵：该材质本帧不绘制。 */
internal const val NO_TEXTURE: Int = Int.MAX_VALUE

/** 透视近平面（顶点像素单位）：越过相机平面的三角形按此裁剪。 */
internal const val NEAR_EPS: Float = 0.05f

/** 有向面积边函数（屏幕空间）。 */
internal fun edge(a: Vec3, b: Vec3, p: Vec3): Float =
    (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)

/** 渲染输入：模型数据、材质索引 → 纹理、外层显隐。 */
internal class SceneParams(
    /** 臂型对应的模型数据（骨架绑定同一结构的节点树） */
    val data: ModelData,
    /** 材质索引 → 纹理；null 的材质跳过绘制 */
    val textures: List<Texture?>,
    val outerLayer: Boolean,
)

/** 单个模型组装三角形时使用的临时缓冲，由帧或场景持有并跨帧复用。 */
internal class CollectScratch {
    val world: ArrayList<Mat4?> = ArrayList()
    val chain: ArrayList<Int> = ArrayList()
    val slots: ArrayList<Int> = ArrayList()
    val vertices: ArrayList<TransformedVertex> = ArrayList()
}

/** 光栅化三角形：投影后屏幕坐标、纹理像素坐标与光照明暗系数。 */
internal class Tri(
    val p: Array<Vec3>,
    /** 每顶点视深 w；全零 = 正交（仿射插值路径），非零 = 透视校正路径 */
    val w: FloatArray,
    val uv: Array<Vec2>,
    val shade: Float,
    /** 纹理槽位（本帧纹理表下标） */
    val tex: Int,
    /** 所属实例 id（拾取缓冲写入；0 = 无拾取） */
    val instance: Int,
    /** 跳过光照 LUT，片段颜色按 alpha 预乘一次。 */
    val unlit: Boolean,
)

internal class TransformedVertex(val position: Vec3, val uv: Vec2)

/** 调试用部件变换快照：类型、包围盒尺寸与列主序世界矩阵
 * （平移列为包围盒中心的变换结果）。 */
internal class PartTransform(
    val kind: String,
    val size: FloatArray,
    val matrix: FloatArray,
)

/** 压扁以脚底为锚，双脚下沉为零，头顶随脉冲下压；叠加整体偏航。 */
internal fun globalTransform(pose: Skeleton): Mat4 =
    Mat4.fromRotationY(pose.modelYaw() + frontYaw()) *
        Mat4.fromTranslation(Vec3(0f, -12f, 0f)) *
        Mat4.fromScale(Vec3(1f, pose.squash, 1f)) *
        Mat4.fromTranslation(Vec3(0f, 12f, 0f))

/** 节点局部矩阵：驱动节点取姿态值，未驱动节点回退静止 TRS。 */
private fun localMatrix(data: ModelData, pose: Skeleton, node: Int): Mat4 {
    val n = data.nodes[node]
    val t: Vec3
    val r: Quat
    if (data.driven[node]) {
        t = pose.translations[node]
        r = pose.rotations[node]
    } else {
        t = n.restTranslation
        r = n.restRotation
    }
    return Mat4.fromTranslation(t) * Mat4.fromQuat(r) * Mat4.fromScale(n.restScale)
}

/** 沿父链上溯并自顶向下 memoize 节点世界矩阵。 */
internal fun nodeWorld(
    data: ModelData,
    pose: Skeleton,
    global: Mat4,
    node: Int,
    world: ArrayList<Mat4?>,
    chain: ArrayList<Int>,
): Mat4 {
    chain.clear()
    var cur = node
    while (world[cur] == null) {
        chain.add(cur)
        val parent = data.nodes[cur].parent ?: break
        cur = parent
    }
    while (chain.isNotEmpty()) {
        val n = chain.removeAt(chain.size - 1)
        val parent = data.nodes[n].parent?.let { world[it] ?: Mat4.IDENTITY } ?: global
        world[n] = parent * localMatrix(data, pose, n)
    }
    return world[node] ?: Mat4.IDENTITY
}

/** 组装一个模型实例的全部三角形（追加式：table/out 可跨实例累积，
 * 供场景把多个实例汇进同一张纹理表与同一趟光栅化）。 */
internal fun collectTris(
    skeleton: Skeleton,
    scene: SceneParams,
    light: Lighting,
    width: Int,
    height: Int,
    cameraDistance: Float,
    cameraTargetYOffset: Float,
    scratch: CollectScratch,
    table: ArrayList<Texture>,
    out: ArrayList<Tri>,
) {
    val view = legacyBasisWithCamera(
        Vec2(width.toFloat(), height.toFloat()),
        cameraDistance,
        cameraTargetYOffset,
    )
    collectTrisView(skeleton, scene, light, view, Mat4.IDENTITY, 0, scratch, table, out)
}

/** 视图基 + 实例矩阵版本：场景渲染入口（instanceId 写入拾取缓冲）。 */
internal fun collectTrisView(
    skeleton: Skeleton,
    scene: SceneParams,
    light: Lighting,
    view: ViewBasis,
    instanceMatrix: Mat4,
    instanceId: Int,
    scratch: CollectScratch,
    table: ArrayList<Texture>,
    out: ArrayList<Tri>,
) {
    collectTrisViewImpl(
        skeleton, scene, light, view, instanceMatrix, instanceId,
        scratch, table, out, duplicateLayers = false,
    )
}

/** 仅供回归测试复现旧实现：重复的外层会被相同深度拦截，不改变输出。 */
internal fun collectTrisWithDuplicateLayers(
    skeleton: Skeleton,
    scene: SceneParams,
    light: Lighting,
    width: Int,
    height: Int,
    cameraDistance: Float,
    cameraTargetYOffset: Float,
    scratch: CollectScratch,
    table: ArrayList<Texture>,
    out: ArrayList<Tri>,
) {
    val view = legacyBasisWithCamera(
        Vec2(width.toFloat(), height.toFloat()),
        cameraDistance,
        cameraTargetYOffset,
    )
    collectTrisViewImpl(
        skeleton, scene, light, view, Mat4.IDENTITY, 0,
        scratch, table, out, duplicateLayers = true,
    )
}

private fun collectTrisViewImpl(
    skeleton: Skeleton,
    scene: SceneParams,
    light: Lighting,
    view: ViewBasis,
    instanceMatrix: Mat4,
    instanceId: Int,
    scratch: CollectScratch,
    table: ArrayList<Texture>,
    out: ArrayList<Tri>,
    duplicateLayers: Boolean,
) {
    val data = scene.data
    val global = instanceMatrix * globalTransform(skeleton)
    val world = scratch.world
    val chain = scratch.chain
    val slots = scratch.slots
    val vertices = scratch.vertices
    world.clear()
    repeat(data.nodes.size) { world.add(null) }
    chain.clear()

    fun worldOf(node: Int): Mat4 = nodeWorld(data, skeleton, global, node, world, chain)

    // 将本实例的材质映射到帧级纹理槽，跳过无纹理材质。
    slots.clear()
    for (texture in scene.textures) {
        if (texture != null) {
            slots.add(table.size)
            table.add(texture)
        } else {
            slots.add(NO_TEXTURE)
        }
    }
    fun slotOf(item: DrawItem): Int =
        slots.getOrNull(item.material) ?: NO_TEXTURE

    // 保持树先序；外层与基础层共用同一趟组装，避免重复提交相同三角形。
    for (item in data.drawList) {
        if (item.layer && !scene.outerLayer) {
            continue
        }
        val slot = slotOf(item)
        if (slot == NO_TEXTURE) {
            continue
        }
        emitItem(
            data, scene, light, view, item, slot, instanceId,
            worldOf(item.node), vertices, out,
        )
    }
    if (duplicateLayers && scene.outerLayer) {
        val layers = ArrayList<Pair<Int, Float>>()
        for ((index, item) in data.drawList.withIndex()) {
            if (!item.layer || slotOf(item) == NO_TEXTURE) {
                continue
            }
            val w = worldOf(item.node)
            val z = view.projectView(w.transformPoint3(item.center)).first.z
            layers.add(index to z)
        }
        // 按 z 降序（total order），并列取原序在前
        layers.sortWith { a, b ->
            val cmp = -a.second.compareTo(b.second)
            if (cmp != 0) cmp else a.first - b.first
        }
        for ((index, _) in layers) {
            val item = data.drawList[index]
            emitItem(
                data, scene, light, view, item, slotOf(item), instanceId,
                worldOf(item.node), vertices, out,
            )
        }
    }
}

/** 把一个绘制项的三角形写入输出（顶点变换、投影、近平面裁剪、剔除、明暗）。 */
private fun emitItem(
    data: ModelData,
    scene: SceneParams,
    light: Lighting,
    view: ViewBasis,
    item: DrawItem,
    slot: Int,
    instanceId: Int,
    world: Mat4,
    vertices: ArrayList<TransformedVertex>,
    out: ArrayList<Tri>,
) {
    val primitive = data.primitive(item)
    val texture = scene.textures[item.material]
        ?: error("emitting item without texture")
    val tw = texture.width.toFloat()
    val th = texture.height.toFloat()

    // 索引共享的顶点只变换和换算 UV 一次。
    vertices.clear()
    val count = primitive.positions.size / 3
    for (index in 0 until count) {
        vertices.add(
            TransformedVertex(
                position = world.transformPoint3(
                    Vec3(
                        primitive.positions[index * 3],
                        primitive.positions[index * 3 + 1],
                        primitive.positions[index * 3 + 2],
                    )
                ),
                uv = Vec2(
                    primitive.uvs[index * 2] * tw,
                    primitive.uvs[index * 2 + 1] * th,
                ),
            )
        )
    }
    for (k in 0 until primitive.indices.size step 3) {
        val i0 = primitive.indices[k]
        val i1 = primitive.indices[k + 1]
        val i2 = primitive.indices[k + 2]
        val positions = arrayOf(
            vertices[i0].position, vertices[i1].position, vertices[i2].position,
        )
        val uvs = arrayOf(vertices[i0].uv, vertices[i1].uv, vertices[i2].uv)
        // 法线随世界旋转（压扁为轴向对齐缩放，归一化后方向不变）
        val normal = world.transformVector3(
            Vec3(
                primitive.normals[i0 * 3],
                primitive.normals[i0 * 3 + 1],
                primitive.normals[i0 * 3 + 2],
            )
        ).normalize()
        val shade = light.shade(normal)

        if (!view.perspective()) {
            val p = arrayOf(
                view.projectView(positions[0]).first,
                view.projectView(positions[1]).first,
                view.projectView(positions[2]).first,
            )
            // 背面剔除：屏幕坐标系 y 向下，正面三角形面积为负（缠绕已在
            // 加载时统一为外向）；外层保持双面绘制，对齐盒体路径行为。
            val area = edge(p[0], p[1], p[2])
            if (!item.layer && area >= 0f) {
                continue
            }
            out.add(
                Tri(
                    p, floatArrayOf(0f, 0f, 0f), uvs, shade, slot, instanceId, false,
                )
            )
            continue
        }

        // 透视：w 全部在近平面前 → 直投影；否则按近平面裁剪成
        // 凸多边形再扇形拆分（最多四顶点、两个三角形）。
        val ws = floatArrayOf(
            view.rawDepth(positions[0]),
            view.rawDepth(positions[1]),
            view.rawDepth(positions[2]),
        )
        if (ws[0] >= NEAR_EPS && ws[1] >= NEAR_EPS && ws[2] >= NEAR_EPS) {
            pushPerspectiveTri(view, positions, uvs, shade, item.layer, slot, instanceId, out)
            continue
        }
        // 顶点缓冲：(位置, UV, w)
        val polyP = arrayOf(positions[0], positions[1], positions[2], positions[2])
        val polyU = arrayOf(uvs[0], uvs[1], uvs[2], uvs[2])
        val polyW = floatArrayOf(ws[0], ws[1], ws[2], ws[2])
        var polyCount = 0
        for (kk in 0 until 3) {
            val cv = polyP[kk]
            val cu = polyU[kk]
            val cw = polyW[kk]
            val n = (kk + 1) % 3
            val nv = positions[n]
            val nu = uvs[n]
            val nw = ws[n]
            val curIn = cw >= NEAR_EPS
            val nxtIn = nw >= NEAR_EPS
            if (curIn) {
                polyP[polyCount] = cv
                polyU[polyCount] = cu
                polyW[polyCount] = cw
                polyCount++
            }
            if (curIn != nxtIn) {
                val t = (NEAR_EPS - cw) / (nw - cw)
                polyP[polyCount] = cv.lerp(nv, t)
                polyU[polyCount] = cu.lerp(nu, t)
                polyW[polyCount] = NEAR_EPS
                polyCount++
            }
        }
        if (polyCount < 3) {
            continue
        }
        for (fan in 1 until polyCount - 1) {
            pushPerspectiveTri(
                view,
                arrayOf(polyP[0], polyP[fan], polyP[fan + 1]),
                arrayOf(polyU[0], polyU[fan], polyU[fan + 1]),
                shade, item.layer, slot, instanceId, out,
            )
        }
    }
}

/** 投影并剔除一个透视三角形，写入输出。 */
private fun pushPerspectiveTri(
    view: ViewBasis,
    positions: Array<Vec3>,
    uvs: Array<Vec2>,
    shade: Float,
    layer: Boolean,
    slot: Int,
    instanceId: Int,
    out: ArrayList<Tri>,
) {
    val pw0 = view.projectView(positions[0])
    val pw1 = view.projectView(positions[1])
    val pw2 = view.projectView(positions[2])
    val p = arrayOf(pw0.first, pw1.first, pw2.first)
    val area = edge(p[0], p[1], p[2])
    if (!layer && area >= 0f) {
        return
    }
    out.add(
        Tri(
            p,
            floatArrayOf(pw0.second, pw1.second, pw2.second),
            uvs, shade, slot, instanceId, false,
        )
    )
}

/** 调试：当前帧各部件的类型、包围盒尺寸与列主序世界矩阵。 */
internal fun partTransforms(skeleton: Skeleton, scene: SceneParams): List<PartTransform> {
    val data = scene.data
    val global = globalTransform(skeleton)
    val world = ArrayList<Mat4?>(data.nodes.size)
    repeat(data.nodes.size) { world.add(null) }
    val chain = ArrayList<Int>()
    val parts = ArrayList<PartTransform>()
    for (item in data.drawList) {
        val w = nodeWorld(data, skeleton, global, item.node, world, chain)
        // 平移列替换为包围盒中心的变换结果
        val center = w.transformPoint3(item.center)
        val matrix = Mat4.fromCols(
            Vec4(w.xAxis.x, w.xAxis.y, w.xAxis.z, 0f),
            Vec4(w.yAxis.x, w.yAxis.y, w.yAxis.z, 0f),
            Vec4(w.zAxis.x, w.zAxis.y, w.zAxis.z, 0f),
            Vec4(center.x, center.y, center.z, 1f),
        )
        parts.add(
            PartTransform(
                kind = if (materialIsCape(data.materials[item.material].name)) "cape" else "skin",
                size = floatArrayOf(item.extents.x, item.extents.y, item.extents.z),
                matrix = matrix.toColsArray(),
            )
        )
    }
    return parts
}
