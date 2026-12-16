/*
 * Nish Client
 * Based on Zalith Launcher 2 (GPL-3.0)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.movtery.zalithlauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.movtery.zalithlauncher.setting.enums.isLauncherInDarkTheme

/**
 * 灰色主题：把内部的 MaterialTheme 配色换成纯灰色，用于设置界面
 */
@Composable
fun GrayTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val scheme = if (isLauncherInDarkTheme()) {
        base.copy(
            primary = Color(0xFFD2D2D7), onPrimary = Color(0xFF2B2B2F),
            primaryContainer = Color(0xFF4A4A50), onPrimaryContainer = Color(0xFFEBEBEF),
            secondary = Color(0xFFC6C6CB), onSecondary = Color(0xFF2E2E32),
            secondaryContainer = Color(0xFF47474D), onSecondaryContainer = Color(0xFFE6E6EA),
            tertiary = Color(0xFFBEBEC4), onTertiary = Color(0xFF2E2E32),
            tertiaryContainer = Color(0xFF424248), onTertiaryContainer = Color(0xFFE2E2E6),
            background = Color(0xFF131315), onBackground = Color(0xFFE6E6EA),
            surface = Color(0xFF131315), onSurface = Color(0xFFE6E6EA),
            surfaceVariant = Color(0xFF3A3A3F), onSurfaceVariant = Color(0xFFC9C9CE),
            outline = Color(0xFF8E8E94), outlineVariant = Color(0xFF48484E),
            inverseSurface = Color(0xFFE6E6EA), inverseOnSurface = Color(0xFF2E2E32),
            inversePrimary = Color(0xFF5A5A60),
            surfaceDim = Color(0xFF131315), surfaceBright = Color(0xFF3A3A3F),
            surfaceContainerLowest = Color(0xFF0E0E10), surfaceContainerLow = Color(0xFF1B1B1E),
            surfaceContainer = Color(0xFF202024), surfaceContainerHigh = Color(0xFF2A2A2E),
            surfaceContainerHighest = Color(0xFF353539)
        )
    } else {
        base.copy(
            primary = Color(0xFF55555B), onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFE0E0E5), onPrimaryContainer = Color(0xFF1B1B1F),
            secondary = Color(0xFF626268), onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFE3E3E8), onSecondaryContainer = Color(0xFF1E1E22),
            tertiary = Color(0xFF6A6A70), onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFE6E6EB), onTertiaryContainer = Color(0xFF212125),
            background = Color(0xFFF7F7F9), onBackground = Color(0xFF1B1B1F),
            surface = Color(0xFFF7F7F9), onSurface = Color(0xFF1B1B1F),
            surfaceVariant = Color(0xFFE3E3E8), onSurfaceVariant = Color(0xFF46464B),
            outline = Color(0xFF77777D), outlineVariant = Color(0xFFC8C8CD),
            inverseSurface = Color(0xFF303034), inverseOnSurface = Color(0xFFF2F2F6),
            inversePrimary = Color(0xFFC6C6CB),
            surfaceDim = Color(0xFFDADADF), surfaceBright = Color(0xFFF7F7F9),
            surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF1F1F4),
            surfaceContainer = Color(0xFFECECF0), surfaceContainerHigh = Color(0xFFE6E6EA),
            surfaceContainerHighest = Color(0xFFE0E0E5)
        )
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = content
    )
}
