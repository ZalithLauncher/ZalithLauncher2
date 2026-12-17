/*
 * Plag Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.tokito.PlagColors
import com.movtery.zalithlauncher.tokito.PlagPalette
import com.movtery.zalithlauncher.tokito.TokitoPerf

/** A phase that never moves (the colors are still) */
private val ZeroPhase: () -> Float = { 0f }

/** The Plag Colors that are applied now (null = none): the theme provides it, the pieces that draw the gradient read it */
val LocalPlagPalette = staticCompositionLocalOf<PlagPalette?> { null }

/**
 * Where the animated gradient is now, from 0 to 1 (one full turn of the colors). It is a function on purpose: it is
 * only called inside the draw scopes, so the animation redraws those pieces and never composes anything again.
 */
val LocalPlagPhase = staticCompositionLocalOf<() -> Float> { ZeroPhase }

/**
 * The animation of the gradient of [palette]. One animation serves the whole launcher (the theme provides it), and it
 * does not run when the colors are still or when [enabled] is false. While the launcher relieves a short lag
 * ([TokitoPerf.lightUi]) the colors are held still where they were, for under a second, and then they go on: the
 * check is made inside the draw scopes (the function that is returned never changes), so a relief recomposes nothing.
 */
@Composable
fun rememberPlagPhase(
    palette: PlagPalette?,
    enabled: Boolean = true,
    clock: State<Long> = LocalPlagClock.current
): () -> Float {
    val speed = palette?.speed ?: 0
    if (!enabled || speed <= 0) return ZeroPhase
    val millis = when (speed) {
        1 -> 16000
        3 -> 3500
        else -> 7000
    }
    val held = remember { floatArrayOf(0f) }
    //the phase comes from the slow clock (a few steps a second): no animation of its own asking for 60 frames a second
    return remember(clock, millis) {
        {
            if (TokitoPerf.lightUi()) {
                held[0]
            } else {
                clock.loop(millis).also { held[0] = it }
            }
        }
    }
}

/** Draws the edge of [shape] with the gradient of [palette], over the content */
fun Modifier.plagGradientStroke(
    palette: PlagPalette,
    shape: Shape,
    phase: () -> Float,
    width: Dp = 1.5.dp
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    val strokeWidth = width.toPx()
    onDrawWithContent {
        drawContent()
        val brush = PlagColors.brush(palette, size, phase())
        if (brush != null) {
            drawOutline(outline = outline, brush = brush, style = Stroke(width = strokeWidth))
        }
    }
}

/** Fills [shape] with the gradient of [palette], behind the content */
fun Modifier.plagGradientFill(
    palette: PlagPalette,
    shape: Shape,
    phase: () -> Float,
    alpha: Float = 1f
): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    onDrawBehind {
        val brush = PlagColors.brush(palette, size, phase())
        if (brush != null) {
            drawOutline(outline = outline, brush = brush, alpha = alpha)
        }
    }
}

/**
 * The Plag Colors button treatment: the selected palette fills the button and draws its animated edge.
 * It is rendered in the draw phase, so the moving gradient does not recompose the button content.
 */
@Composable
fun Modifier.plagButtonSurface(
    shape: Shape,
    selected: Boolean = false,
    strokeWidth: Dp = 1.5.dp
): Modifier {
    val palette = LocalPlagPalette.current ?: return this
    val phase = LocalPlagPhase.current
    val background = MaterialTheme.colorScheme.background
    val edgeColor = if (background.luminance() < 0.5f) Color.White else Color.Black
    val surface = if (selected) this.plagGradientFill(palette, shape, phase) else this
    return surface.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val width = strokeWidth.toPx()
        onDrawWithContent {
            drawContent()
            if (selected) {
                drawOutline(outline = outline, color = edgeColor.copy(alpha = 0.72f), style = Stroke(width = width))
            } else {
                val brush = PlagColors.brush(palette, size, phase())
                if (brush != null) drawOutline(outline = outline, brush = brush, style = Stroke(width = width))
            }
        }
    }
}

/**
 * The animated outline of the Plag Colors, for cards and panels. It does nothing when the colors are not applied or
 * the outline option is off, so it can be put on any piece without cost.
 */
@Composable
fun Modifier.plagOutline(shape: Shape, width: Dp = 1.5.dp): Modifier {
    val palette = LocalPlagPalette.current
    if (palette == null || !palette.outline) return this
    return this.plagGradientStroke(palette, shape, LocalPlagPhase.current, width)
}

/** The Plag Colors as the fill of a small piece (a selected mark, an indicator). Nothing when the colors are not applied. */
@Composable
fun Modifier.plagAccentFill(shape: Shape, alpha: Float = 1f): Modifier {
    val palette = LocalPlagPalette.current ?: return this
    return this.plagGradientFill(palette, shape, LocalPlagPhase.current, alpha)
}
