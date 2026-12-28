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

/** 渲染趟拆分结果：不透明趟 + 半透明趟（视深远→近）。 */
internal class RenderPlan<T>(val opaque: List<T>, val translucent: List<T>)

/**
 * 渲染趟模型（两后端共享的唯一规则）：
 * OPAQUE（写深度，按装配/提交序）→ TRANSLUCENT（不写深度，按视深远→近混合）。
 * 公告板（名称牌）不属于几何趟，由调用序保证最后绘制。
 *
 * depthKey 单调于视深（z 小 = 近）；排序为稳定降序，同键保持输入序。
 */
internal fun <T> planPasses(
    items: List<T>,
    translucent: (T) -> Boolean,
    depthKey: (T) -> Float,
): RenderPlan<T> {
    val opaque = ArrayList<T>(items.size)
    val translucent = ArrayList<T>()
    for (item in items) {
        if (translucent(item)) translucent.add(item) else opaque.add(item)
    }
    translucent.sortByDescending(depthKey)
    return RenderPlan(opaque, translucent)
}
