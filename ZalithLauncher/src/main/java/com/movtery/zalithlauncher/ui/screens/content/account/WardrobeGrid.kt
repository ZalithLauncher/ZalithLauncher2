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

package com.movtery.zalithlauncher.ui.screens.content.account

import kotlin.math.ceil
import kotlin.math.roundToInt

/** 槽位最小宽，小屏密度的下限 */
const val WARDROBE_SLOT_MIN_WIDTH_DP = 96f
/** 槽位最大宽，大屏槽位顶到此值后转为加列 */
const val WARDROBE_SLOT_MAX_WIDTH_DP = 160f
/** 列数取整的偏好槽位宽 */
const val WARDROBE_SLOT_TARGET_WIDTH_DP = 128f
/** 槽位横向间距 */
const val WARDROBE_SLOT_GAP_DP = 12f

/** 缩略图渲染最小宽，沿用既有出图基准 */
const val WARDROBE_RENDER_MIN_WIDTH_PX = 256
/** 缩略图渲染最大宽，恰好覆盖最大槽位在 3x 密度下的需求 */
const val WARDROBE_RENDER_MAX_WIDTH_PX = 512
/** 渲染宽量化步长，量化档作为缓存键避免布局抖动使缓存整体失效 */
const val WARDROBE_RENDER_WIDTH_STEP_PX = 64
/** 位图宽高比固定 1:2，渲染高恒为渲染宽的 2 倍 */
const val WARDROBE_RENDER_HEIGHT_RATIO = 2

// 位图（0.5 宽高比）在槽位（0.68）内按高度贴合，再经 UI 1.45 倍居中放大：
// 1:1 清晰度所需位图宽 = 槽位高px × 1.45 ÷ 2 = 槽位宽px × 1.45 / (2 × 0.68)
private const val RENDER_WIDTH_PER_SLOT_PX = 1.45f / (2f * 0.68f)

/**
 * 计算衣橱槽位列数：槽位宽约束在 [96, 160]dp 弹性带内，
 * 列数向 128dp 目标取整，大屏上槽位先长大、顶到上限才加列。
 */
fun computeWardrobeColumnCount(availableWidthDp: Float): Int {
    val width = availableWidthDp.coerceAtLeast(WARDROBE_SLOT_MIN_WIDTH_DP)
    val full = width + WARDROBE_SLOT_GAP_DP
    val minColumns = ceil(full / (WARDROBE_SLOT_MAX_WIDTH_DP + WARDROBE_SLOT_GAP_DP)).toInt()
    val maxColumns = (full / (WARDROBE_SLOT_MIN_WIDTH_DP + WARDROBE_SLOT_GAP_DP)).toInt().coerceAtLeast(1)
    // 极窄面板上带宽无解（如可用宽 180dp：1 列超上限、2 列破下限），维持旧行为取少列
    if (maxColumns < minColumns) return maxColumns
    val targetColumns = (full / (WARDROBE_SLOT_TARGET_WIDTH_DP + WARDROBE_SLOT_GAP_DP)).roundToInt()
    return targetColumns.coerceIn(minColumns, maxColumns)
}

/** 按列数均分可用宽后的槽位宽，与行布局的 weight 均分一致 */
fun computeWardrobeSlotWidthDp(availableWidthDp: Float, columnCount: Int): Float {
    val columns = columnCount.coerceAtLeast(1)
    val width = availableWidthDp.coerceAtLeast(WARDROBE_SLOT_MIN_WIDTH_DP)
    return (width - (columns - 1) * WARDROBE_SLOT_GAP_DP) / columns
}

/**
 * 按槽位宽与屏幕密度计算缩略图渲染宽：
 * 满足 1:1 清晰度需求后按 64px 向上量化，并钳制在 [256, 512]px。
 */
fun computeWardrobeRenderWidthPx(slotWidthDp: Float, density: Float): Int {
    val required = slotWidthDp * density * RENDER_WIDTH_PER_SLOT_PX
    val quantized = ceil(required / WARDROBE_RENDER_WIDTH_STEP_PX).toInt() * WARDROBE_RENDER_WIDTH_STEP_PX
    return quantized.coerceIn(WARDROBE_RENDER_MIN_WIDTH_PX, WARDROBE_RENDER_MAX_WIDTH_PX)
}
