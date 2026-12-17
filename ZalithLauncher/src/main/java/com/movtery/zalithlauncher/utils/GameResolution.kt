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

package com.movtery.zalithlauncher.utils

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.movtery.zalithlauncher.setting.RendererSettings
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import kotlin.math.roundToInt

private const val CUSTOM_RESOLUTION_MIN_SCALE = 0.2f    // 20%
private const val CUSTOM_RESOLUTION_MAX_SCALE = 3f      // 300%

/**
 * 自定义分辨率的合法范围
 */
fun customResolutionRange(screenSide: Int): IntRange {
    val min = getDisplayFriendlyRes(
        (screenSide * CUSTOM_RESOLUTION_MIN_SCALE).roundToInt().coerceAtLeast(2),
        1f
    ).coerceAtLeast(2)
    val max = (screenSide * CUSTOM_RESOLUTION_MAX_SCALE).roundToInt()
    return min..max.coerceAtLeast(min)
}

/**
 * 游戏画面的显示布局与坐标换算
 * @param renderSize 游戏渲染分辨率
 * @param displaySize 游戏画面在屏幕上的显示尺寸
 * @param offset 显示区域相对屏幕左上角的偏移（等比缩放居中时的黑边）
 */
data class GameDisplayLayout(
    val renderSize: IntSize,
    val displaySize: IntSize,
    val offset: IntOffset
) {
    /**
     * 将全屏布局坐标换算为游戏渲染坐标
     */
    fun mapToGame(position: Offset): Offset {
        val scaleX = renderSize.width / displaySize.width.toFloat()
        val scaleY = renderSize.height / displaySize.height.toFloat()
        return Offset(
            (position.x - offset.x) * scaleX,
            (position.y - offset.y) * scaleY
        )
    }
}

/**
 * 根据规则计算游戏的渲染分辨率
 * 自定义规则下，宽高限制在屏幕真实尺寸的 20%–300% 以内，
 * 非正数视为未初始化，回退为屏幕尺寸
 */
fun computeGameRenderSize(
    screenSize: IntSize,
    rule: ResolutionRule,
    percentage: Int,
    customWidth: Int,
    customHeight: Int
): IntSize {
    val size = if (rule == ResolutionRule.CUSTOM) {
        fun fixCustomSide(value: Int, screenSide: Int): Int {
            val sanitized = value.takeIf { it > 0 } ?: screenSide
            return getDisplayFriendlyRes(sanitized.coerceIn(customResolutionRange(screenSide)), 1f)
        }
        IntSize(
            width = fixCustomSide(customWidth, screenSize.width),
            height = fixCustomSide(customHeight, screenSize.height)
        )
    } else {
        val scale = percentage / 100f
        IntSize(
            width = getDisplayFriendlyRes(screenSize.width, scale),
            height = getDisplayFriendlyRes(screenSize.height, scale)
        )
    }
    // Freedreno's GMEM transfers require padding to four rows in imported framebuffers.
    return IntSize(
        width = (size.width - size.width % 4).coerceAtLeast(4),
        height = (size.height - size.height % 4).coerceAtLeast(4)
    )
}

/**
 * 读取当前设置，计算游戏的渲染分辨率
 */
fun computeGameRenderSize(screenSize: IntSize): IntSize = computeGameRenderSize(
    screenSize = screenSize,
    rule = RendererSettings.resolutionRule.flow.value,
    percentage = RendererSettings.resolutionRatio.flow.value,
    customWidth = RendererSettings.customResolutionWidth.flow.value,
    customHeight = RendererSettings.customResolutionHeight.flow.value,
)

/**
 * 可观察版本：任意相关设置变化时重新计算游戏的渲染分辨率
 */
@Composable
fun rememberGameRenderSize(screenSize: IntSize): IntSize {
    val rule = RendererSettings.resolutionRule.state
    val percentage = RendererSettings.resolutionRatio.state
    val customWidth = RendererSettings.customResolutionWidth.state
    val customHeight = RendererSettings.customResolutionHeight.state
    return remember(screenSize, rule, percentage, customWidth, customHeight) {
        computeGameRenderSize(screenSize, rule, percentage, customWidth, customHeight)
    }
}

class GameDisplayLayoutState(initialLayout: GameDisplayLayout) {
    var current: GameDisplayLayout = initialLayout
        private set

    fun update(layout: GameDisplayLayout) {
        current = layout
    }
}

/**
 * 在屏幕尺寸不变时保持缓存对象稳定，仅在相关设置变化时重算显示布局
 */
@Composable
fun rememberGameDisplayLayoutState(screenSize: IntSize): GameDisplayLayoutState {
    val rule = RendererSettings.resolutionRule.state
    val percentage = RendererSettings.resolutionRatio.state
    val customWidth = RendererSettings.customResolutionWidth.state
    val customHeight = RendererSettings.customResolutionHeight.state
    val layout = remember(screenSize, rule, percentage, customWidth, customHeight) {
        val renderSize = computeGameRenderSize(
            screenSize = screenSize,
            rule = rule,
            percentage = percentage,
            customWidth = customWidth,
            customHeight = customHeight
        )
        if (rule == ResolutionRule.CUSTOM) {
            computeGameDisplayLayout(screenSize, renderSize)
        } else {
            GameDisplayLayout(
                renderSize = renderSize,
                displaySize = screenSize,
                offset = IntOffset.Zero
            )
        }
    }
    return remember(screenSize) {
        GameDisplayLayoutState(layout)
    }.apply { update(layout) }
}

/**
 * 计算自定义分辨率的显示布局
 */
fun computeGameDisplayLayout(screenSize: IntSize, renderSize: IntSize): GameDisplayLayout {
    val scale = minOf(
        screenSize.width / renderSize.width.toFloat(),
        screenSize.height / renderSize.height.toFloat()
    )
    val displaySize = IntSize(
        width = (renderSize.width * scale).roundToInt().coerceIn(1, screenSize.width),
        height = (renderSize.height * scale).roundToInt().coerceIn(1, screenSize.height)
    )
    return GameDisplayLayout(
        renderSize = renderSize,
        displaySize = displaySize,
        offset = IntOffset(
            x = (screenSize.width - displaySize.width) / 2,
            y = (screenSize.height - displaySize.height) / 2
        )
    )
}

/**
 * 获取设备屏幕的真实宽高（px）
 */
fun getRealScreenSize(context: Context): IntSize {
    val metrics = context.resources.displayMetrics
    return IntSize(metrics.widthPixels, metrics.heightPixels)
}

/**
 * 自定义分辨率尚未初始化时，以设备屏幕真实宽高填充
 */
fun ensureCustomResolutionInitialized(context: Context) {
    if (RendererSettings.customResolutionWidth.getValue() > 0 &&
        RendererSettings.customResolutionHeight.getValue() > 0
    ) return

    val screenSize = getRealScreenSize(context)
    RendererSettings.customResolutionWidth.save(screenSize.width)
    RendererSettings.customResolutionHeight.save(screenSize.height)
}
