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

/** 视线方向（project 与法线剔除共用）：(30, 23, 70) 的归一化。 */
internal val VIEW_FORWARD: Vec3 = Vec3(
    30f / 79.55501241279521f,
    23f / 79.55501241279521f,
    70f / 79.55501241279521f,
)

/** 旧固定机位的相机-模型距离（(30,23,70) 的模长）。 */
internal const val LEGACY_VIEW_DISTANCE: Float = 79.55501241279521f

/** 视图基：世界坐标 → 屏幕坐标的投影参数。旧固定机位与场景相机
 * 都投影为同一组基，光栅化端只有一条代码路径。 */
class ViewBasis internal constructor(
    internal val right: Vec3,
    internal val up: Vec3,
    internal val dir: Vec3,
    /** 被减去的视点（与顶点同单位） */
    internal val origin: Vec3,
    /** 顶点单位 → 屏幕像素（正交取景系数；透视模式为注视解算用的
     * 目标深度处等效系数） */
    internal val scale: Float,
    internal val width: Float,
    internal val height: Float,
    /** 焦距（像素，垂直 FOV 折算）；正交模式未用 */
    internal val focal: Float,
    /** 相机距离（与顶点同单位）；正交模式未用 */
    internal val distance: Float,
    /** 透视模式：投影带 1/w 除法，深度为 -1/w */
    private val perspective: Boolean,
) {
    fun perspective(): Boolean = perspective
    fun right(): Vec3 = right
    fun up(): Vec3 = up

    /** 视深 w（沿视线到相机的距离，顶点像素单位，未夹取）。 */
    fun rawDepth(v: Vec3): Float = distance - (v - origin).dot(dir)

    /** 投影。返回 (屏幕坐标, 视深 w)；正交模式 w 恒为 0（仿射路径）。 */
    fun projectView(v: Vec3): Pair<Vec3, Float> {
        val rel = v - origin
        if (!perspective) {
            val z = -rel.dot(dir)
            val xy = Vec3(
                width / 2f + rel.dot(right) * scale,
                height / 2f - rel.dot(up) * scale,
                z,
            )
            return xy to 0f
        }
        // 透视：w 为沿视线到相机的距离；z 存 -1/w（屏幕线性插值
        // 自动透视正确）。w 过小视为贴住近平面。
        val w = maxOf(distance - rel.dot(dir), 1e-3f)
        val inv = 1f / w
        val xy = Vec3(
            width / 2f + rel.dot(right) * focal * inv,
            height / 2f - rel.dot(up) * focal * inv,
            -inv,
        )
        return xy to w
    }

    companion object {
        /** 由相机的正交基参数构造（正交模式）。 */
        fun ortho(
            right: Vec3,
            up: Vec3,
            dir: Vec3,
            origin: Vec3,
            scale: Float,
            width: Float,
            height: Float,
        ): ViewBasis = ViewBasis(right, up, dir, origin, scale, width, height, 0f, 0f, false)

        /** 透视模式构造：`focal` 为垂直 FOV 折算的焦距（像素）。 */
        fun perspective(
            right: Vec3,
            up: Vec3,
            dir: Vec3,
            origin: Vec3,
            focal: Float,
            distance: Float,
            width: Float,
            height: Float,
        ): ViewBasis = ViewBasis(
            right, up, dir, origin,
            // 注视解算的屏幕差换算系数：目标深度处的世界单位 → 像素。
            focal / maxOf(distance, 1e-3f),
            width, height, focal, distance, true,
        )
    }
}

/** 旧固定机位基（顶点为模型像素单位）：与 project() 逐位一致。 */
internal fun legacyBasis(view: Vec2): ViewBasis {
    val forward = VIEW_FORWARD
    val right = Vec3.Y.cross(forward).normalize()
    val up = forward.cross(right)
    return ViewBasis.ortho(
        right, up, forward,
        Vec3(0f, 15f, 0f),
        view.x / 44f,
        view.x, view.y,
    )
}

/** 旧固定机位的相对距离缩放：1 保持原取景，值越大模型越小。
 * 正交投影不改变视角，仅按距离比例调整取景系数。 */
internal fun legacyBasisWithDistance(view: Vec2, distance: Float): ViewBasis =
    legacyBasisWithCamera(view, distance, 0f)

/** 旧固定机位叠加竖直注视点偏移；零偏移沿用原始基，保证逐位一致。 */
internal fun legacyBasisWithCamera(view: Vec2, distance: Float, targetYOffset: Float): ViewBasis {
    val basis = legacyBasis(view)
    // 眼位与 lookAt 同步竖直移动，只改变构图中心，不改变视图基或缩放。
    val originY = if (targetYOffset.isFinite()) basis.origin.y + targetYOffset else basis.origin.y
    // 距离只控制正交缩放，不改变视线方向。
    return ViewBasis.ortho(
        basis.right, basis.up, basis.dir,
        Vec3(basis.origin.x, originY, basis.origin.z),
        basis.scale / maxOf(distance, 1e-3f),
        basis.width, basis.height,
    )
}

/** legacy 正交投影矩阵，深度保持 CPU 光栅的“越小越近”约定。 */
internal fun legacyViewProjection(width: Float, height: Float, distance: Float): Mat4 =
    legacyViewProjectionWithCamera(width, height, distance, 0f)

internal fun legacyViewProjectionWithCamera(
    width: Float,
    height: Float,
    distance: Float,
    targetYOffset: Float,
): Mat4 {
    val basis = legacyBasisWithCamera(Vec2(width, height), distance, targetYOffset)
    val sx = 2f * basis.scale / width
    val sy = 2f * basis.scale / height
    // 模型范围远小于 256 个顶点单位，线性映射不会触碰近远裁剪面。
    val depth = 1f / 256f
    val right = basis.right
    val up = basis.up
    val dir = basis.dir
    val origin = basis.origin
    return Mat4.fromCols(
        Vec4(right.x * sx, up.x * sy, -dir.x * depth, 0f),
        Vec4(right.y * sx, up.y * sy, -dir.y * depth, 0f),
        Vec4(right.z * sx, up.z * sy, -dir.z * depth, 0f),
        Vec4(
            -right.dot(origin) * sx,
            -up.dot(origin) * sy,
            dir.dot(origin) * depth,
            1f,
        ),
    )
}
