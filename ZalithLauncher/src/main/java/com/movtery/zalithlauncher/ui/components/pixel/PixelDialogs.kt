/*
 * Plag Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Plag Launcher contributors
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

package com.movtery.zalithlauncher.ui.components.pixel

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/*
 * Plag Launcher: Neon 2, the windows (dialogs) of the launcher. They are a dark glass with a line of light around
 * them, in the colors of the theme that the player chose. It replaces the old pixel art look ("Retro"); there is no
 * switch for it anymore, every dialog is neon.
 */

/** The Material colors that the content of a dialog sees (dark, with the accent and the second color of the chosen theme) */
private fun neonColorScheme(p: PixelPalette) = darkColorScheme(
    primary = p.accent,
    onPrimary = p.onAccent,
    primaryContainer = p.accentDark,
    onPrimaryContainer = Color.White,
    //the sliders and the switches inside a dialog light up from "primary" to "tertiary"
    secondary = p.secondLight,
    onSecondary = p.night,
    secondaryContainer = p.secondDark,
    onSecondaryContainer = p.text,
    tertiary = p.second,
    onTertiary = Color.White,
    background = p.panel,
    onBackground = p.text,
    surface = p.panel,
    onSurface = p.text,
    surfaceVariant = p.panelAlt,
    onSurfaceVariant = p.textDim,
    outline = p.second,
    outlineVariant = p.line,
    error = PixelColors.Red,
    onError = Color.White,
    errorContainer = Color(0xFF7A1D22),
    onErrorContainer = Color(0xFFFFD9DA),
    surfaceContainerLowest = p.night,
    surfaceContainerLow = p.well,
    surfaceContainer = p.panelAlt,
    surfaceContainerHigh = lerp(p.panelAlt, p.line, 0.30f),
    surfaceContainerHighest = lerp(p.panelAlt, p.line, 0.55f),
    //cardColor() of the launcher is surfaceBright: the old dialogs get the glass of the new ones
    surfaceBright = p.panel,
    surfaceDim = p.night
)

/**
 * Everything inside gets the dark neon colors (a dialog is dark in every theme of the launcher). The font and the
 * corners are the ones of the launcher: the font that the player chose is the font of the dialogs too.
 */
@Composable
fun PixelTheme(content: @Composable () -> Unit) {
    val palette = PixelState.palette
    val scheme = remember(palette) { neonColorScheme(palette) }
    MaterialTheme(
        colorScheme = scheme,
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        CompositionLocalProvider(LocalContentColor provides PixelColors.Text, content = content)
    }
}

/** Room that the glow of a window needs around it */
private val GlowRoom = 8.dp

@Composable
private fun NeonDialogShell(
    onDismiss: () -> Unit,
    maxWidth: Dp,
    caption: String?,
    dismissOnOutside: Boolean,
    onClose: (() -> Unit)?,
    scroll: Boolean,
    title: @Composable () -> Unit,
    backPress: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnBackPress = backPress, usePlatformDefaultWidth = false)
    ) {
        PixelTheme {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(dismissOnOutside) {
                        if (dismissOnOutside) detectTapGestures { onDismiss() }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                val availableHeight = maxHeight
                NeonBackdrop(modifier = Modifier.matchParentSize())
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    NeonPanel(
                        modifier = Modifier
                            .padding(GlowRoom)
                            .widthIn(max = maxWidth)
                            .fillMaxWidth()
                            .heightIn(max = availableHeight - GlowRoom * 2 - (if (caption != null) 34.dp else 0.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { }
                    ) {
                        Column {
                            NeonTitleBar(onClose = onClose) {
                                ProvideTextStyle(
                                    MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                ) { title() }
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                content = content
                            )
                        }
                    }
                    if (caption != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        NeonText(
                            text = caption,
                            color = PixelColors.PinkLight,
                            size = NeonTextSize.SMALL,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/**
 * A neon dialog with free content: the title bar, the content (it scrolls when it does not fit) and, under the
 * window, an optional line of text ([caption]).
 */
@Composable
fun PixelDialog(
    title: String,
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") modifier: Modifier = Modifier,
    caption: String? = null,
    maxWidth: Dp = 720.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    NeonDialogShell(
        onDismiss = onDismiss,
        maxWidth = maxWidth,
        caption = caption,
        dismissOnOutside = true,
        onClose = onDismiss,
        scroll = true,
        title = {
            NeonText(
                text = title,
                color = PixelColors.Text,
                size = NeonTextSize.TITLE,
                maxLines = 2,
                textAlign = TextAlign.Center
            )
        },
        content = content
    )
}

/**
 * The same slots as the Material `AlertDialog`, but it is a neon window (the title goes in the bar, the buttons at the
 * end). The old dialogs of the launcher use this.
 */
@Composable
fun TokitoAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    @Suppress("UNUSED_PARAMETER") modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    properties: DialogProperties = DialogProperties()
) {
    NeonDialogShell(
        onDismiss = onDismissRequest,
        maxWidth = 460.dp,
        caption = null,
        dismissOnOutside = properties.dismissOnClickOutside,
        onClose = null,
        scroll = false,
        backPress = properties.dismissOnBackPress,
        title = { title?.invoke() },
        content = {
            if (text != null) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    )
}

/**
 * The surface of a dialog that has its own window and layout (edit, list, progress...): a neon panel. The glow of the
 * panel goes outside of it, so leave a few dp of room around it.
 */
@Composable
fun DialogSurface(
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") shadowElevation: Dp = 6.dp,
    content: @Composable () -> Unit
) {
    PixelTheme {
        NeonPanel(modifier = modifier) { content() }
    }
}

/**
 * The button of a dialog. [primary] is the "do it" button (the light of the theme, with a check), the other one is
 * the "give up" button (a dim glass, with a cross).
 */
@Composable
fun TokitoDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true
) {
    NeonButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        tone = if (primary) PixelTones.Pink else PixelTones.Dark,
        icon = if (primary) NeonIcon.CHECK else NeonIcon.CLOSE,
        enabled = enabled,
        selected = primary
    )
}

/**
 * Plag Launcher: the `Dialog` window of the old screens (the files import it as `Dialog`). Everything inside gets the
 * dark neon colors, the font of the launcher and the corners of the launcher.
 */
@Composable
fun PixelAwareDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        PixelTheme(content)
    }
}
