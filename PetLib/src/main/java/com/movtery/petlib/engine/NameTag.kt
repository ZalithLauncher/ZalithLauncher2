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

private const val HEAD_TOP: Float = 8f
private const val NAME_TAG_OFFSET: Float = 8f
private const val NAME_TAG_HEIGHT: Float = 4f

/** 跟随头部关节的无光照纹理公告板（渲染端在相机平面内展开）。 */
internal class Billboard internal constructor(
    val center: Vec3,
    val right: Vec3,
    val up: Vec3,
    val halfWidth: Float,
    val halfHeight: Float,
) {
    /** 左上、左下、右上、右下；UV 原点在纹理左上角。 */
    fun vertices(): Array<Pair<Vec3, Vec2>> {
        val x = right * halfWidth
        val y = up * halfHeight
        return arrayOf(
            (center - x + y) to Vec2(0f, 0f),
            (center - x - y) to Vec2(0f, 1f),
            (center + x + y) to Vec2(1f, 0f),
            (center + x - y) to Vec2(1f, 1f),
        )
    }

    companion object {
        internal fun create(anchor: Vec3, right: Vec3, up: Vec3, aspect: Float): Billboard {
            val halfHeight = NAME_TAG_HEIGHT * 0.5f
            return Billboard(anchor, right, up, halfHeight * aspect, halfHeight)
        }
    }
}

/** 取实时头部与帽层网格顶点的较高者，再上移半格（8 模型像素）。 */
internal fun headAnchor(data: ModelData, skeleton: Skeleton, outerLayer: Boolean): Vec3? {
    val head = data.joint("Head") ?: return null
    val global = globalTransform(skeleton)
    val world = ArrayList<Mat4?>(data.nodes.size)
    repeat(data.nodes.size) { world.add(null) }
    val chain = ArrayList<Int>()
    var anchor = nodeWorld(data, skeleton, global, head, world, chain)
        .transformPoint3(Vec3(0f, HEAD_TOP, 0f))
    for (item in data.drawList) {
        val name = data.nodes[item.node].name
        if (name != "Head_2" && (name != "Hat_Layer" || !outerLayer)) {
            continue
        }
        val localTop = item.center + Vec3(0f, item.extents.y * 0.5f, 0f)
        val top = nodeWorld(data, skeleton, global, item.node, world, chain)
            .transformPoint3(localTop)
        if (top.y > anchor.y) {
            anchor = top
        }
    }
    return anchor + Vec3(0f, NAME_TAG_OFFSET, 0f)
}

internal fun billboard(
    data: ModelData,
    skeleton: Skeleton,
    texture: Texture,
    outerLayer: Boolean,
    view: ViewBasis,
): Billboard? {
    if (texture.width == 0 || texture.height == 0) {
        return null
    }
    val anchor = headAnchor(data, skeleton, outerLayer) ?: return null
    return Billboard.create(
        anchor,
        view.right(),
        view.up(),
        texture.width.toFloat() / texture.height.toFloat(),
    )
}

/** 把公告板作为无拾取、无光照的两个三角形追加到 CPU 帧。 */
internal fun nameTagCollect(
    skeleton: Skeleton,
    texture: Texture,
    outerLayer: Boolean,
    view: ViewBasis,
    table: ArrayList<Texture>,
    out: ArrayList<Tri>,
) {
    val board = billboard(skeleton.model, skeleton, texture, outerLayer, view) ?: return
    val slot = table.size
    table.add(texture)
    val vertices = board.vertices().map { (position, uv) ->
        view.projectView(position).first to
            Vec2(uv.x * texture.width.toFloat(), uv.y * texture.height.toFloat())
    }
    for (indices in arrayOf(intArrayOf(0, 1, 2), intArrayOf(2, 1, 3))) {
        out.add(
            Tri(
                p = arrayOf(
                    vertices[indices[0]].first,
                    vertices[indices[1]].first,
                    vertices[indices[2]].first,
                ),
                w = floatArrayOf(0f, 0f, 0f),
                uv = arrayOf(
                    vertices[indices[0]].second,
                    vertices[indices[1]].second,
                    vertices[indices[2]].second,
                ),
                shade = 1f,
                tex = slot,
                instance = 0,
                unlit = true,
                translucent = texture.hasTranslucency,
            )
        )
    }
}
