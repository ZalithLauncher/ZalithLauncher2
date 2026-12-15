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
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.animation.SwapTimeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Plag Launcher: the trail of flames that spreads over the screen, in the chosen colors, when the Plag Colors change
 * (the kind of colors, or a preset). It takes the place of the animation of the drop of colors, that is left for a
 * later update.
 *
 * It is a single drawing over the whole launcher that does not take any touch, lasts about a second and a half, and
 * is not drawn when the launcher lightens itself for a recording or a live, nor when the animations are off.
 */
object PlagFlame {
    /** One burst of flames: [colors] (at least two) go along every flame, [origin] is where it starts in the window */
    class Burst(val id: Long, val colors: List<Color>, val origin: Offset?)

    internal val burst = MutableStateFlow<Burst?>(null)

    private var counter = 0L

    /**
     * Starts a burst. [origin] is where the player touched, in window coordinates (null: the bottom of the screen).
     * It does nothing when the player turned the flames off in the Plag Colors page.
     */
    fun fire(colors: List<Color>, origin: Offset?) {
        if (!AllSettings.plagColorFlame.getValue()) return
        if (colors.size < 2) return
        counter += 1L
        burst.value = Burst(counter, colors, origin)
    }
}

/** The layer that shows the bursts. It goes over everything, in the main screen of the launcher. */
@Composable
fun PlagFlameOverlay() {
    val current by PlagFlame.burst.collectAsStateWithLifecycle()
    val now = current
    if (now != null) {
        key(now.id) { FlameStage(now) }
    }
}

private const val TOTAL_MS = 1600
private const val TONGUES = 30
private const val TRAIL = 8
private const val TRAIL_GAP = 0.04f

/** One tongue of fire: where it goes, when it starts, how long it lives and how it sways */
private class Tongue(
    val angle: Float,
    val reach: Float,
    val delay: Float,
    val life: Float,
    val wobble: Float,
    val phase: Float,
    val size: Float,
    val hue: Float
)

private fun makeTongues(seed: Long): List<Tongue> {
    val rng = Random(seed)
    return List(TONGUES) {
        //most of the flames go up and to the sides, some go anywhere: the fire spreads
        val up = rng.nextFloat() < 0.72f
        val angle = if (up) {
            (-PI / 2 + (rng.nextFloat() - 0.5f) * 2.7f).toFloat()
        } else {
            (rng.nextFloat() * 2f * PI).toFloat()
        }
        Tongue(
            angle = angle,
            reach = 0.35f + rng.nextFloat() * 0.65f,
            delay = rng.nextFloat() * 0.22f,
            life = 0.5f + rng.nextFloat() * 0.3f,
            wobble = 0.4f + rng.nextFloat() * 0.9f,
            phase = rng.nextFloat() * 6.28f,
            size = 5f + rng.nextFloat() * 7f,
            hue = rng.nextFloat()
        )
    }
}

@Composable
private fun FlameStage(burst: PlagFlame.Burst) {
    val progress = remember { Animatable(0f) }
    var corner by remember { mutableStateOf(Offset.Zero) }
    //no flames when the animations of the launcher are off
    val allowed = !SwapTimeline.isSwapClosed()
    val tongues = remember(burst.id) { makeTongues(burst.id) }

    LaunchedEffect(burst.id, allowed) {
        if (allowed) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(durationMillis = TOTAL_MS, easing = LinearEasing))
        }
        //over (or not allowed): the next burst starts from nothing
        if (PlagFlame.burst.value === burst) PlagFlame.burst.value = null
    }

    if (allowed) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { corner = it.positionInWindow() }
        ) {
            val p = progress.value
            if (p > 0f && p < 1f) {
                val start = burst.origin?.let { it - corner } ?: Offset(size.width / 2f, size.height * 0.9f)
                drawFlames(p, start, burst.colors, tongues)
            }
        }
    }
}

/** The color at [pos] (0..1) along the list of colors */
private fun colorAt(colors: List<Color>, pos: Float): Color {
    if (colors.size == 1) return colors[0]
    val x = pos.coerceIn(0f, 1f) * (colors.size - 1)
    val i = x.toInt().coerceAtMost(colors.size - 2)
    return lerp(colors[i], colors[i + 1], x - i)
}

private fun DrawScope.drawFlames(p: Float, origin: Offset, colors: List<Color>, tongues: List<Tongue>) {
    val reachPx = max(size.width, size.height) * 0.62f
    //one dp, in pixels
    val unit = density

    //the glow of the place where the fire starts
    val glow = (1f - p * 1.4f).coerceIn(0f, 1f)
    if (glow > 0f) {
        val glowRadius = 150f * unit
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(colorAt(colors, 0.1f).copy(alpha = 0.5f * glow), Color.Transparent),
                center = origin,
                radius = glowRadius
            ),
            radius = glowRadius,
            center = origin
        )
    }

    for (tongue in tongues) {
        val local = (p - tongue.delay) / tongue.life
        if (local <= 0f || local >= 1f) continue
        for (k in 0 until TRAIL) {
            val lk = local - k * TRAIL_GAP
            if (lk <= 0f) break
            val run = 1f - (1f - lk).pow(2.2f) //fast at the start, slower at the end
            val dist = reachPx * tongue.reach * run
            val rise = reachPx * 0.30f * lk * lk //hot air goes up
            val sway = sin(lk * 9f + tongue.phase) * tongue.wobble * 16f * unit * lk
            val x = origin.x + cos(tongue.angle) * dist - sin(tongue.angle) * sway
            val y = origin.y + sin(tongue.angle) * dist + cos(tongue.angle) * sway - rise
            val taper = 1f - k.toFloat() / TRAIL
            val fade = (1f - lk).coerceIn(0f, 1f).pow(1.3f)
            val radius = tongue.size * unit * taper * (1f - 0.55f * lk)
            if (radius <= 0.5f) continue
            val base = colorAt(colors, (tongue.hue + k * 0.07f) % 1f)
            //the head of the flame is the hottest part: it goes toward white
            val hot = lerp(base, Color.White, 0.45f * taper * (1f - lk))
            drawCircle(
                color = hot.copy(alpha = (0.9f * fade * taper).coerceIn(0f, 1f)),
                radius = radius,
                center = Offset(x, y)
            )
        }
    }
}
