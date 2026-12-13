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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.ui.theme.NeonLights
import com.movtery.zalithlauncher.ui.theme.PlagCorners
import com.movtery.zalithlauncher.ui.theme.neonGlass

/*
 * Plag Launcher: Neon 2, the look of the windows (dialogs) of the launcher: dark glass, a thin line of light around it
 * that goes from the main color of the theme to its second color, a soft glow and two small flares of light on the
 * middle of the top and bottom edges (the look of the photo of the neon pieces). It replaces the old pixel art look
 * ("Retro") everywhere: the font is the one of the launcher (the one that the player chose) and the corners follow
 * the corners of the launcher.
 *
 * The package keeps its old name ("pixel") because the dialogs of the whole launcher import it from here.
 */

/**
 * The colors of the windows. They come from the chosen theme of the launcher (the window of a pink theme glows pink, the
 * one of the Plag theme is black, white and gray), see [PixelPalette.from]. "Accent" is the main color of the theme and
 * "second" is its second color.
 */
@Immutable
class PixelPalette(
    val night: Color,
    val panel: Color,
    val panelAlt: Color,
    val well: Color,
    val line: Color,
    val accent: Color,
    val accentLight: Color,
    val accentDark: Color,
    val onAccent: Color,
    val second: Color,
    val secondLight: Color,
    val secondDark: Color,
    val text: Color,
    val textDim: Color,
    val emptyCell: Color
) {
    val toneAccent: PixelTone = toneOf(accent)
    val toneSecond: PixelTone = toneOf(second)
    val toneDark: PixelTone = PixelTone(
        face = line,
        light = lerp(line, Color.White, 0.30f),
        dark = panelAlt,
        edge = night,
        content = textDim
    )

    companion object {
        /** The first colors of the windows: pink and purple */
        val Sakura = PixelPalette(
            night = Color(0xFF140A2B), panel = Color(0xFF231247), panelAlt = Color(0xFF2A1655),
            well = Color(0xFF190B35), line = Color(0xFF4A2A8C),
            accent = Color(0xFFFF5FA8), accentLight = Color(0xFFFFA3CF), accentDark = Color(0xFFC23A7E),
            onAccent = Color.White,
            second = Color(0xFF6B45C9), secondLight = Color(0xFF9B7CEB), secondDark = Color(0xFF3F2480),
            text = Color(0xFFF6EEFF), textDim = Color(0xFFB9A6E8), emptyCell = Color(0xFF3A2368)
        )

        /** A dark palette (a window is dark in every theme) made from the accent and the second color of [scheme] */
        fun from(scheme: ColorScheme): PixelPalette {
            val accent = scheme.primary
            val second = scheme.secondary
            val base = Color(0xFF09090D)
            val tint = lerp(second, accent, 0.5f)
            fun deep(t: Float) = lerp(base, tint, t)
            return PixelPalette(
                night = deep(0.10f), panel = deep(0.19f), panelAlt = deep(0.24f), well = deep(0.14f), line = deep(0.46f),
                accent = accent,
                accentLight = lerp(accent, Color.White, 0.42f),
                accentDark = lerp(accent, Color.Black, 0.36f),
                onAccent = if (accent.luminance() > 0.55f) Color(0xFF101014) else Color.White,
                second = second,
                secondLight = lerp(second, Color.White, 0.38f),
                secondDark = lerp(second, Color.Black, 0.45f),
                text = lerp(Color.White, tint, 0.08f),
                textDim = lerp(Color.White, tint, 0.42f),
                emptyCell = deep(0.30f)
            )
        }
    }
}

/** The palette in use: the theme of the launcher sets it (see ZalithLauncherTheme), the windows only read it */
object PixelState {
    var palette: PixelPalette by mutableStateOf(PixelPalette.Sakura)

    /** Called by the theme of the launcher every time its colors change */
    fun update(scheme: ColorScheme) {
        val next = PixelPalette.from(scheme)
        val old = palette
        if (old.accent != next.accent || old.second != next.second) palette = next
    }
}

object PixelColors {
    val Night: Color get() = PixelState.palette.night
    val Panel: Color get() = PixelState.palette.panel
    val PanelAlt: Color get() = PixelState.palette.panelAlt
    val Well: Color get() = PixelState.palette.well
    val Line: Color get() = PixelState.palette.line
    val Pink: Color get() = PixelState.palette.accent
    val PinkLight: Color get() = PixelState.palette.accentLight
    val PinkDark: Color get() = PixelState.palette.accentDark
    val OnPink: Color get() = PixelState.palette.onAccent
    val Purple: Color get() = PixelState.palette.second
    val PurpleLight: Color get() = PixelState.palette.secondLight
    val PurpleDark: Color get() = PixelState.palette.secondDark
    val Text: Color get() = PixelState.palette.text
    val TextDim: Color get() = PixelState.palette.textDim
    val EmptyCell: Color get() = PixelState.palette.emptyCell
    val Yellow = Color(0xFFFFD23F)
    val Orange = Color(0xFFFFA63B)
    val Cyan = Color(0xFF47C9FF)
    val Green = Color(0xFF35D27A)
    val Red = Color(0xFFE5484D)
}

/** Colors of a button: the face (the tint of the glass), the lit edge, the dark one and the color of its text */
@Immutable
class PixelTone(
    val face: Color,
    val light: Color,
    val dark: Color,
    val edge: Color,
    val content: Color = Color.White
)

/** The tone of a button made from one color */
private fun toneOf(face: Color): PixelTone = PixelTone(
    face = face,
    light = lerp(face, Color.White, 0.45f),
    dark = lerp(face, Color.Black, 0.38f),
    edge = lerp(face, Color.Black, 0.72f),
    content = if (face.luminance() > 0.55f) Color(0xFF14141A) else Color.White
)

object PixelTones {
    val Pink: PixelTone get() = PixelState.palette.toneAccent
    val Purple: PixelTone get() = PixelState.palette.toneSecond
    val Dark: PixelTone get() = PixelState.palette.toneDark
    val Blue = PixelTone(Color(0xFF2FA8E8), Color(0xFF8BDBFF), Color(0xFF1C6EA6), Color(0xFF0B3351))
    val Red = PixelTone(Color(0xFFE5484D), Color(0xFFFF9A9D), Color(0xFF9C2229), Color(0xFF470E12))
    val Green = PixelTone(Color(0xFF2FCB6E), Color(0xFF8AF3B3), Color(0xFF1B8A47), Color(0xFF093B1D))
    val Yellow = PixelTone(Color(0xFFFFC72E), Color(0xFFFFE68F), Color(0xFFC98A00), Color(0xFF5C3B00), Color(0xFF3A2400))
}

// ------------------------------------------------------------------------------------------------------------ text

/** The sizes of the text of the windows, in sp */
enum class NeonTextSize(val points: Float) {
    MICRO(10f),
    SMALL(12f),
    NORMAL(15f),
    TITLE(19f)
}

/** A text of the windows: the font is the one of the launcher, in semi bold */
@Composable
fun NeonText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PixelColors.Text,
    size: NeonTextSize = NeonTextSize.SMALL,
    maxLines: Int = 1,
    textAlign: TextAlign? = null
) {
    val base = MaterialTheme.typography.bodyMedium
    Text(
        text = text,
        modifier = modifier,
        color = color,
        style = base.copy(
            fontSize = size.points.sp,
            lineHeight = (size.points * 1.3f).sp,
            fontWeight = FontWeight.SemiBold
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign
    )
}

// ------------------------------------------------------------------------------------------------------------ icons

/** The small icons that the windows need, drawn as lines (not as pixels) */
enum class NeonIcon { CHECK, CLOSE, PLUS }

private fun DrawScope.drawNeonIcon(icon: NeonIcon, color: Color) {
    val side = size.minDimension
    val width = side * 0.14f
    fun at(x: Float, y: Float) = Offset(x * side, y * side)
    when (icon) {
        NeonIcon.CLOSE -> {
            drawLine(color = color, start = at(0.25f, 0.25f), end = at(0.75f, 0.75f), strokeWidth = width, cap = StrokeCap.Round)
            drawLine(color = color, start = at(0.75f, 0.25f), end = at(0.25f, 0.75f), strokeWidth = width, cap = StrokeCap.Round)
        }
        NeonIcon.PLUS -> {
            drawLine(color = color, start = at(0.5f, 0.2f), end = at(0.5f, 0.8f), strokeWidth = width, cap = StrokeCap.Round)
            drawLine(color = color, start = at(0.2f, 0.5f), end = at(0.8f, 0.5f), strokeWidth = width, cap = StrokeCap.Round)
        }
        NeonIcon.CHECK -> {
            val path = Path().apply {
                moveTo(at(0.2f, 0.54f).x, at(0.2f, 0.54f).y)
                lineTo(at(0.42f, 0.76f).x, at(0.42f, 0.76f).y)
                lineTo(at(0.8f, 0.28f).x, at(0.8f, 0.28f).y)
            }
            drawPath(path = path, color = color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun NeonIconView(
    icon: NeonIcon,
    modifier: Modifier = Modifier,
    tint: Color = Color.White
) {
    Canvas(modifier = modifier.size(14.dp)) {
        drawNeonIcon(icon, tint)
    }
}

// ----------------------------------------------------------------------------------------------------------- pieces

/**
 * A panel of neon glass: the dark glass tinted by [tint], the line of light around it and the glow outside of it.
 * The glow goes outside of the panel, so leave about 8 dp of room around it.
 */
@Composable
fun NeonPanel(
    modifier: Modifier = Modifier,
    tint: Color = PixelColors.Panel,
    accent: Color = PixelColors.Pink,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit
) {
    val second = PixelState.palette.second
    val lights = remember(accent, second) { NeonLights(main = accent, second = second) }
    Box(
        modifier = modifier
            .neonGlass(
                shape = RoundedCornerShape(PlagCorners.of(18.dp)),
                lights = lights,
                glow = 7.dp,
                line = 1.6.dp,
                fillAlpha = 0.95f,
                ink = tint,
                solid = true
            )
            .padding(2.dp),
        contentAlignment = contentAlignment,
        content = content
    )
}

/** A button of neon glass: the glass is tinted by the face of the [tone], the line of light goes from its lit edge to its face */
@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: PixelTone = PixelTones.Pink,
    icon: NeonIcon? = null,
    enabled: Boolean = true,
    size: NeonTextSize = NeonTextSize.SMALL,
    selected: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val lights = remember(tone) { NeonLights(main = tone.light, second = tone.face) }
    //the glass is a dark tint of the tone (never the plain color), so the white text can be read in every theme
    val night = PixelColors.Night
    val ink = remember(tone, night, selected) { lerp(night, tone.face, if (selected) 0.52f else 0.30f) }
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .graphicsLayer {
                val scale = if (pressed) 0.96f else 1f
                scaleX = scale
                scaleY = scale
            }
            .neonGlass(
                shape = RoundedCornerShape(PlagCorners.of(12.dp)),
                lights = lights,
                glow = if (selected) 7.dp else 4.dp,
                fillAlpha = if (selected) 0.92f else 0.78f,
                flares = false,
                ink = ink
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            if (icon != null) NeonIconView(icon = icon)
            NeonText(text = text, color = Color.White, size = size)
        }
    }
}

/** The square close button of a title bar: red glass with a cross */
@Composable
fun NeonCloseButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tone = PixelTones.Red
    val lights = remember { NeonLights(main = tone.light, second = tone.face) }
    Box(
        modifier = modifier
            .size(30.dp)
            .neonGlass(
                shape = RoundedCornerShape(PlagCorners.of(10.dp)),
                lights = lights,
                glow = 4.dp,
                fillAlpha = 0.50f,
                flares = false,
                ink = tone.face
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        NeonIconView(icon = NeonIcon.CLOSE)
    }
}

/** A line of light that goes from the main color to the second one and fades at both ends */
@Composable
fun NeonDivider(modifier: Modifier = Modifier) {
    val palette = PixelState.palette
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .drawBehind {
                val line = Brush.horizontalGradient(listOf(Color.Transparent, palette.accent, palette.second, Color.Transparent))
                drawRect(
                    brush = line,
                    topLeft = Offset(0f, -2.dp.toPx()),
                    size = Size(size.width, 6.dp.toPx()),
                    alpha = 0.18f
                )
                drawRect(brush = line)
            }
    )
}

/** Two soft glows in the corners of the screen around a dialog (they do not move, so they cost nothing) */
@Composable
fun NeonBackdrop(modifier: Modifier = Modifier) {
    val palette = PixelState.palette
    Canvas(modifier = modifier) {
        val reach = size.maxDimension * 0.7f
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(palette.accent.copy(alpha = 0.18f), Color.Transparent),
                center = Offset.Zero,
                radius = reach
            )
        )
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(palette.second.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width, size.height),
                radius = reach
            )
        )
    }
}

/** The bar on top of a window: the title in the middle, the close button at the end and a line of light under it */
@Composable
fun NeonTitleBar(onClose: (() -> Unit)?, title: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = if (onClose != null) 10.dp else 16.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        //an empty box as wide as the close button keeps the title in the middle of the window
        if (onClose != null) Box(modifier = Modifier.size(30.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { title() }
        if (onClose != null) NeonCloseButton(onClick = onClose)
    }
    NeonDivider()
}
