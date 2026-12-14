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

package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.ui.theme.NeonInk
import com.movtery.zalithlauncher.ui.theme.NeonLights
import com.movtery.zalithlauncher.ui.theme.rememberNeonLights
import kotlin.math.roundToInt

/*
 * Plag Launcher: Neon 2 controls, the slider and the switch of the whole launcher.
 *
 * - The slider is a dark groove with a thin line of light; the part that is filled is a bar of light that goes from the
 *   main color to the second color of the theme, and the thumb is a ring of the same light with a glow.
 * - The switch is a pill: off it is a dark glass with a dim line, on it lights up in the colors of the theme.
 *
 * Both have the same parameters as the Material ones (the files import them with the name "Slider" and "Switch"), so
 * every slider and switch of the launcher took the new look without changing how it is used. Everything is drawn in the
 * draw phase, so moving them costs no recomposition.
 */

private val ThumbSize = 22.dp
private val GrooveHeight = 10.dp

/** The height of a slider whose caller gives none (a caller that gives a height keeps it) */
private val SliderMinHeight = 40.dp

/** What the controls do when they are off */
private const val DISABLED_ALPHA = 0.45f

/**
 * The slider of the launcher. It is drawn here and not with the Material slider: the Material one changes its parts from
 * version to version (the call with a custom thumb and track stopped existing in Material 1.5) and it is never lower than
 * 48 dp, while the launcher needs thin sliders. It has the same parameters as the Material one, so every slider took the new
 * look without changing how it is used (the parameter [colors] is kept only for that, the lights come from the theme).
 *
 * A tap sets the value, a drag along the bar moves it, and the vertical drags are left to the list that holds the slider.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun NeonSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() }
) {
    val lights = rememberNeonLights()
    val pressed by interactionSource.collectIsPressedAsState()
    var dragging by remember { mutableStateOf(false) }
    val active = pressed || dragging

    val change by rememberUpdatedState(onValueChange)
    val finished by rememberUpdatedState(onValueChangeFinished)

    val start = valueRange.start
    val end = valueRange.endInclusive
    val span = (end - start).coerceAtLeast(1e-6f)
    val fraction = ((value - start) / span).coerceIn(0f, 1f)
    val thumbPx = with(LocalDensity.current) { ThumbSize.toPx() }

    //the value under the finger: the track goes from half a thumb to half a thumb away from the sides
    fun valueAt(x: Float, width: Float): Float {
        val room = (width - thumbPx).coerceAtLeast(1f)
        val place = ((x - thumbPx / 2f) / room).coerceIn(0f, 1f)
        val snapped = if (steps > 0) (place * (steps + 1)).roundToInt().toFloat() / (steps + 1) else place
        return (start + snapped * span).coerceIn(start, end)
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = SliderMinHeight)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(start, end), start..end, steps)
                if (enabled) {
                    setProgress { target ->
                        change(target.coerceIn(start, end))
                        finished?.invoke()
                        true
                    }
                }
            }
            .pointerInput(enabled, start, end, steps, thumbPx) {
                if (enabled) {
                    detectTapGestures(
                        onPress = { offset ->
                            val press = PressInteraction.Press(offset)
                            interactionSource.tryEmit(press)
                            val released = tryAwaitRelease()
                            interactionSource.tryEmit(
                                if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press)
                            )
                        },
                        onTap = { offset ->
                            change(valueAt(offset.x, size.width.toFloat()))
                            finished?.invoke()
                        }
                    )
                }
            }
            .pointerInput(enabled, start, end, steps, thumbPx) {
                if (enabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            change(valueAt(offset.x, size.width.toFloat()))
                        },
                        onDragEnd = {
                            dragging = false
                            finished?.invoke()
                        },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { pointer, _ ->
                            pointer.consume()
                            change(valueAt(pointer.position.x, size.width.toFloat()))
                        }
                    )
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(ThumbSize)
        ) {
            drawNeonSlider(fraction = fraction, steps = steps, lights = lights, enabled = enabled, active = active)
        }
    }
}

/** The groove, the bar of light that fills it, the marks of the steps and the thumb (everything in the draw phase) */
private fun DrawScope.drawNeonSlider(
    fraction: Float,
    steps: Int,
    lights: NeonLights,
    enabled: Boolean,
    active: Boolean
) {
    val a = if (enabled) 1f else DISABLED_ALPHA
    val thumb = ThumbSize.toPx()
    val groove = GrooveHeight.toPx()
    val top = (size.height - groove) / 2f
    val round = CornerRadius(groove / 2f)
    val room = (size.width - thumb).coerceAtLeast(0f)
    //the thumb moves from half a thumb to half a thumb away from the sides, so it never hangs outside of the groove
    val thumbX = thumb / 2f + room * fraction
    val lineBrush = Brush.horizontalGradient(
        colors = listOf(lights.main.copy(alpha = 0.55f * a), lights.second.copy(alpha = 0.55f * a)),
        startX = 0f,
        endX = size.width
    )
    val lightBrush = Brush.horizontalGradient(
        colors = listOf(lights.main.copy(alpha = a), lights.second.copy(alpha = a)),
        startX = 0f,
        endX = size.width
    )

    //the groove: dark glass and a thin line
    drawRoundRect(
        color = NeonInk.copy(alpha = 0.85f * a),
        topLeft = Offset(0f, top),
        size = Size(size.width, groove),
        cornerRadius = round
    )
    drawRoundRect(
        brush = lineBrush,
        topLeft = Offset(0f, top),
        size = Size(size.width, groove),
        cornerRadius = round,
        style = Stroke(width = 1.dp.toPx())
    )

    //the filled part: a glow, then the bar of light
    if (thumbX > 0f) {
        for (step in 2 downTo 1) {
            val spread = step * 2.dp.toPx()
            drawRoundRect(
                brush = lightBrush,
                topLeft = Offset(-spread / 2f, top - spread / 2f),
                size = Size(thumbX + spread / 2f, groove + spread),
                cornerRadius = CornerRadius(groove / 2f + spread / 2f),
                alpha = 0.10f * (3 - step)
            )
        }
        drawRoundRect(
            brush = lightBrush,
            topLeft = Offset(0f, top),
            size = Size(thumbX, groove),
            cornerRadius = round
        )
        //a thin shine on the top of the bar
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f * a),
            topLeft = Offset(groove / 2f, top + 1.5.dp.toPx()),
            size = Size((thumbX - groove).coerceAtLeast(0f), 1.5.dp.toPx()),
            cornerRadius = CornerRadius(1f)
        )
    }

    //the marks of the steps, when there are few of them
    if (steps in 1..24) {
        for (index in 0..steps + 1) {
            val x = thumb / 2f + room * index / (steps + 1)
            drawCircle(
                color = Color.White.copy(alpha = (if (x <= thumbX) 0.55f else 0.30f) * a),
                radius = 1.2.dp.toPx(),
                center = Offset(x, size.height / 2f)
            )
        }
    }

    //the thumb: a ring of the same light, with a glow that grows while it is held
    val radius = thumb / 2f
    val thumbCenter = Offset(thumbX, size.height / 2f)
    val glow = if (active) 0.24f else 0.13f
    for (step in 3 downTo 1) {
        drawCircle(
            color = lights.main.copy(alpha = glow * (4 - step) / 3f * a),
            radius = radius + step * 3.dp.toPx() / 2f,
            center = thumbCenter
        )
    }
    drawCircle(color = NeonInk.copy(alpha = a), radius = radius - 1.dp.toPx(), center = thumbCenter)
    drawCircle(
        brush = Brush.linearGradient(
            colors = listOf(lights.main.copy(alpha = a), lights.second.copy(alpha = a)),
            start = Offset(thumbCenter.x - radius, thumbCenter.y - radius),
            end = Offset(thumbCenter.x + radius, thumbCenter.y + radius)
        ),
        radius = radius - 1.1.dp.toPx(),
        center = thumbCenter,
        style = Stroke(width = 2.2.dp.toPx())
    )
    drawCircle(color = Color.White.copy(alpha = 0.92f * a), radius = radius * 0.28f, center = thumbCenter)
}

private val SwitchWidth = 46.dp
private val SwitchHeight = 26.dp

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("UNUSED_PARAMETER")
@Composable
fun NeonSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    colors: SwitchColors? = null,
    interactionSource: MutableInteractionSource? = null
) {
    val lights = rememberNeonLights()
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "neon-switch"
    )
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked,
            interactionSource = source,
            indication = null,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange
        )
    } else {
        Modifier
    }
    Canvas(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(toggle)
            .size(width = SwitchWidth, height = SwitchHeight)
    ) {
        val a = if (enabled) 1f else DISABLED_ALPHA
        val p = progress
        val off = Color(0xFF8A8A96)
        val main = lerp(off, lights.main, p)
        val second = lerp(off, lights.second, p)
        val round = CornerRadius(size.height / 2f)
        val line = 1.5.dp.toPx()
        val sideBrush = Brush.horizontalGradient(colors = listOf(main.copy(alpha = a), second.copy(alpha = a)))

        //a soft glow around the pill while it is on
        if (p > 0.01f) {
            for (step in 2 downTo 1) {
                val spread = step * 2.5.dp.toPx()
                drawRoundRect(
                    brush = sideBrush,
                    topLeft = Offset(-spread, -spread),
                    size = Size(size.width + spread * 2f, size.height + spread * 2f),
                    cornerRadius = CornerRadius(size.height / 2f + spread),
                    alpha = 0.10f * p * (3 - step)
                )
            }
        }
        drawRoundRect(color = NeonInk.copy(alpha = 0.85f * a), size = size, cornerRadius = round)
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    main.copy(alpha = (0.14f + 0.26f * p) * a),
                    second.copy(alpha = (0.14f + 0.26f * p) * a)
                )
            ),
            size = size,
            cornerRadius = round
        )
        drawRoundRect(
            brush = sideBrush,
            topLeft = Offset(line / 2f, line / 2f),
            size = Size(size.width - line, size.height - line),
            cornerRadius = CornerRadius((size.height - line) / 2f),
            style = Stroke(width = line)
        )

        //the thumb: small and dim when off, bigger and lit when on
        val thumbRadius = size.height * (0.27f + 0.08f * p)
        val travel = size.width - size.height
        val center = Offset(size.height / 2f + travel * p, size.height / 2f)
        if (p > 0.01f) {
            drawCircle(color = main.copy(alpha = 0.22f * p * a), radius = thumbRadius + 3.dp.toPx(), center = center)
        }
        drawCircle(
            color = lerp(Color(0xFFB4B4C0), Color.White, p).copy(alpha = a),
            radius = thumbRadius,
            center = center
        )
    }
}
