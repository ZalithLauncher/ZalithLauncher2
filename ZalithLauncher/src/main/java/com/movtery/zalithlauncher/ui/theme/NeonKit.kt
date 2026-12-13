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

package com.movtery.zalithlauncher.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.ui.components.RainbowColors
import com.movtery.zalithlauncher.ui.components.gameFpsColor

/*
 * Plag Launcher: Neon 2.
 *
 * The look of the pieces that float over the game and of the new windows: a dark glass that lets what is behind be seen,
 * a thin line of light around it (bright at the top, in a second color at the bottom), a soft glow outside the line and
 * two small flares of light on the middle of the top and bottom edges. The colors come from the theme that the player
 * chose, so the Plag Colors (and every color theme) reach these pieces by themselves.
 */

/** The dark that is under the glass (not pure black, so the colors of the lights stay warm) */
val NeonInk = Color(0xFF07070C)

/** The two lights of a neon piece: [main] on the line and at the top, [second] at the bottom edge */
@Immutable
class NeonLights(val main: Color, val second: Color)

/** The lights of the launcher: the colors of the theme that the player chose (the Plag Colors reach them too) */
@Composable
fun rememberNeonLights(): NeonLights {
    val cs = MaterialTheme.colorScheme
    return remember(cs.primary, cs.secondary, cs.tertiary) {
        val main = cs.primary
        val second = if (cs.tertiary != main) cs.tertiary else cs.secondary
        NeonLights(main = main, second = second)
    }
}

/**
 * Paints a piece of neon glass behind the content: the glow, the glass, the line of light and the flares.
 * Everything is drawn behind the content, with the cheap drawing of lines and fills (no blur), so it is fine over a game.
 * The glow goes outside of the piece, so the parent must leave about [glow] of room around it.
 */
fun Modifier.neonGlass(
    shape: Shape,
    lights: NeonLights,
    glow: Dp = 6.dp,
    line: Dp = 1.5.dp,
    fillAlpha: Float = 0.58f,
    flares: Boolean = true,
    /** The dark that is under the glass: the dialogs tint it with the color of the theme */
    ink: Color = NeonInk,
    /** For a window that must be read: the top and the bottom are as dark as the middle (the lights only tint them) */
    solid: Boolean = false
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val lineWidth = line.toPx()
    val spread = glow.toPx()
    val topLight = lerp(lights.main, Color.White, 0.55f)
    val edge = Brush.verticalGradient(
        colors = listOf(topLight, lights.main, lights.second),
        startY = 0f,
        endY = size.height
    )
    val glass = Brush.verticalGradient(
        colors = if (solid) {
            listOf(
                lerp(ink, lights.main, 0.20f).copy(alpha = fillAlpha),
                ink.copy(alpha = fillAlpha),
                lerp(ink, lights.second, 0.18f).copy(alpha = fillAlpha)
            )
        } else {
            listOf(
                lights.main.copy(alpha = 0.20f),
                ink.copy(alpha = fillAlpha),
                lights.second.copy(alpha = 0.18f)
            )
        },
        startY = 0f,
        endY = size.height
    )
    val flareStart = size.width * 0.32f
    val flareEnd = size.width * 0.68f
    val flareTop = Brush.horizontalGradient(
        colors = listOf(Color.Transparent, topLight, Color.Transparent),
        startX = flareStart,
        endX = flareEnd
    )
    val flareBottom = Brush.horizontalGradient(
        colors = listOf(Color.Transparent, lights.second, Color.Transparent),
        startX = flareStart,
        endX = flareEnd
    )
    onDrawBehind {
        //the glow: wide and faint lines of the same light, from far to near
        for (step in 3 downTo 1) {
            drawOutline(
                outline = outline,
                brush = edge,
                alpha = 0.06f * (4 - step),
                style = Stroke(width = lineWidth + spread * step * 2f / 3f)
            )
        }
        drawOutline(outline = outline, brush = glass)
        drawOutline(outline = outline, brush = edge, style = Stroke(width = lineWidth))
        if (flares) {
            drawLine(
                brush = flareTop,
                start = Offset(flareStart, 0f),
                end = Offset(flareEnd, 0f),
                strokeWidth = lineWidth * 2.4f,
                cap = StrokeCap.Round
            )
            drawLine(
                brush = flareBottom,
                start = Offset(flareStart, size.height),
                end = Offset(flareEnd, size.height),
                strokeWidth = lineWidth * 2.4f,
                cap = StrokeCap.Round
            )
        }
    }
}

/** A quadratic curve, written as the cubic one (it is the curve that exists in every version of the Path) */
private fun Path.quad(from: Offset, control: Offset, to: Offset) {
    val first = from + (control - from) * (2f / 3f)
    val second = to + (control - to) * (2f / 3f)
    cubicTo(first.x, first.y, second.x, second.y, to.x, to.y)
}

/** A polygon whose corners are rounded by [radius] */
private fun roundedPolygon(points: List<Offset>, radius: Float): Path {
    val path = Path()
    val count = points.size
    for (index in 0 until count) {
        val previous = points[(index + count - 1) % count]
        val current = points[index]
        val next = points[(index + 1) % count]
        val toPrevious = previous - current
        val toNext = next - current
        val first = (radius / toPrevious.getDistance()).coerceAtMost(0.5f)
        val second = (radius / toNext.getDistance()).coerceAtMost(0.5f)
        val start = current + toPrevious * first
        val end = current + toNext * second
        if (index == 0) path.moveTo(start.x, start.y) else path.lineTo(start.x, start.y)
        path.quad(start, current, end)
    }
    path.close()
    return path
}

/** A hexagon with soft corners, flat on the top and the bottom and pointed at the sides (the shape of the menu ball) */
val NeonHexagon: Shape = GenericShape { size, _ ->
    val width = size.width
    val height = size.height
    val points = listOf(
        Offset(0f, height / 2f),
        Offset(width * 0.24f, 0f),
        Offset(width * 0.76f, 0f),
        Offset(width, height / 2f),
        Offset(width * 0.76f, height),
        Offset(width * 0.24f, height)
    )
    addPath(roundedPolygon(points, minOf(width, height) * 0.2f))
}

/** A star of four points with curved sides (the spark that is inside the menu ball) */
fun sparklePath(center: Offset, radius: Float, pinch: Float = 0.17f): Path {
    val k = radius * pinch
    val top = Offset(center.x, center.y - radius)
    val right = Offset(center.x + radius, center.y)
    val bottom = Offset(center.x, center.y + radius)
    val left = Offset(center.x - radius, center.y)
    val path = Path()
    path.moveTo(top.x, top.y)
    path.quad(top, Offset(center.x + k, center.y - k), right)
    path.quad(right, Offset(center.x + k, center.y + k), bottom)
    path.quad(bottom, Offset(center.x - k, center.y + k), left)
    path.quad(left, Offset(center.x - k, center.y - k), top)
    path.close()
    return path
}

/**
 * A small light, like the ones of a device: it has a color, a glow around it and a little shine. A null [color] is the rainbow.
 * [diameter] is the light itself; the glow takes [glowPad] more on every side.
 */
@Composable
fun NeonLight(
    color: Color?,
    modifier: Modifier = Modifier,
    diameter: Dp = 12.dp,
    glowPad: Dp = 4.dp
) {
    val rainbow = remember { Brush.sweepGradient(RainbowColors + RainbowColors.first()) }
    Canvas(modifier = modifier.size(diameter + glowPad * 2)) {
        val radius = diameter.toPx() / 2f
        val glowColor = color ?: RainbowColors[3]
        for (step in 3 downTo 1) {
            drawCircle(
                color = glowColor.copy(alpha = 0.10f * (4 - step)),
                radius = radius + glowPad.toPx() * step / 3f,
                center = center
            )
        }
        if (color != null) {
            drawCircle(color = color, radius = radius, center = center)
        } else {
            drawCircle(brush = rainbow, radius = radius, center = center)
        }
        drawCircle(
            color = Color.White.copy(alpha = 0.55f),
            radius = radius * 0.32f,
            center = center - Offset(radius * 0.28f, radius * 0.28f)
        )
    }
}

/** The light of the FPS: red, orange, yellow, green, cyan and rainbow from 100 FPS (the numbers keep their own color) */
@Composable
fun FpsLight(
    fps: Int,
    modifier: Modifier = Modifier,
    diameter: Dp = 12.dp
) {
    NeonLight(
        color = if (fps > 0) gameFpsColor(fps) else NeonOff,
        modifier = modifier,
        diameter = diameter
    )
}

/** A light with nothing to say (the phone does not tell the number yet) */
val NeonOff = Color(0xFF7A7A85)

/** Light colors for a level from 0 to 100 where a high number is bad (the load of a processor, the memory in use) */
fun loadLightColor(percent: Int): Color = when {
    percent < 0 -> NeonOff
    percent < 65 -> Color(0xFF4CAF50)
    percent < 85 -> Color(0xFFFFD600)
    else -> Color(0xFFF44336)
}

/** Light colors for a level from 0 to 100 where a low number is bad (the battery) */
fun reserveLightColor(percent: Int, charging: Boolean): Color = when {
    charging -> Color(0xFF00BCD4)
    percent < 0 -> NeonOff
    percent >= 40 -> Color(0xFF4CAF50)
    percent >= 20 -> Color(0xFFFFD600)
    else -> Color(0xFFF44336)
}

/** Light colors for a temperature: [warm] and [hot] are where yellow and red begin (a processor runs hotter than a battery) */
fun heatLightColor(celsius: Float, warm: Float, hot: Float): Color = when {
    celsius.isNaN() -> NeonOff
    celsius < warm -> Color(0xFF4CAF50)
    celsius < hot -> Color(0xFFFFD600)
    else -> Color(0xFFF44336)
}

/** The stroke that gives the sparkle a soft edge */
fun sparkleGlowStroke(width: Float): Stroke = Stroke(width = width, join = StrokeJoin.Round)
