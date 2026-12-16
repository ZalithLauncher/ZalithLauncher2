/*
 * Nish Client
 * Based on Zalith Launcher 2 (GPL-3.0)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.movtery.zalithlauncher.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.UiComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.setting.enums.isLauncherInDarkTheme
import com.movtery.zalithlauncher.ui.screens.content.elements.backgroundGlass

/**
 * 液态玻璃：半透明灰色底色
 * 有启动器背景图且开启模糊时，底下会是真实的毛玻璃模糊
 */
@Composable
fun liquidGlassTint(): Color =
    if (isLauncherInDarkTheme()) Color(0xFF2E2E32).copy(alpha = 0.46f)
    else Color(0xFFF1F1F4).copy(alpha = 0.58f)

/**
 * 液态玻璃：菜单、设置项上的小控件底色（比卡片更透一点）
 */
@Composable
fun liquidGlassItemColor(): Color =
    if (isLauncherInDarkTheme()) Color.White.copy(alpha = 0.10f)
    else Color.White.copy(alpha = 0.45f)

/**
 * 液态玻璃：玻璃边缘的高光描边（左上亮、右下暗）
 */
@Composable
fun liquidGlassBorder(): BorderStroke {
    val dark = isLauncherInDarkTheme()
    val bright = Color.White.copy(alpha = if (dark) 0.42f else 0.85f)
    val dim = Color.White.copy(alpha = if (dark) 0.06f else 0.20f)
    return BorderStroke(
        width = 1.dp,
        brush = Brush.linearGradient(listOf(bright, dim, bright.copy(alpha = bright.alpha * 0.5f)))
    )
}

@Composable
private fun liquidGlassSheen(): Brush {
    val dark = isLauncherInDarkTheme()
    return Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.14f else 0.45f),
            Color.White.copy(alpha = 0.02f)
        )
    )
}

/**
 * 液态玻璃卡片，用法与 [BackgroundCard] 相同
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = CardDefaults.shape,
    tint: Color = liquidGlassTint(),
    blur: Int = LauncherSettings.backgroundBlur.state,
    border: BorderStroke? = liquidGlassBorder(),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = tint,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = border
    ) {
        Column(
            modifier = Modifier
                .backgroundGlass(blur, tint, true)
                .background(liquidGlassSheen()),
            content = content
        )
    }
}

/**
 * 可点击的液态玻璃卡片
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = CardDefaults.shape,
    tint: Color = liquidGlassTint(),
    blur: Int = LauncherSettings.backgroundBlur.state,
    border: BorderStroke? = liquidGlassBorder(),
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable @UiComposable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = tint,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = tint
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = border,
        onClick = onClick,
        enabled = enabled
    ) {
        Column(
            modifier = Modifier
                .backgroundGlass(blur, tint, true)
                .background(liquidGlassSheen()),
            content = content
        )
    }
}
