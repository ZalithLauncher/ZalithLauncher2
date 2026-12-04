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

package com.movtery.zalithlauncher.note_weaver.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.ui.screens.content.elements.DisabledAlpha
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun VerticalSlider(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.width(96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(80.dp)
                .height(32.dp)
                .clip(CircleShape)
                .background(
                    if (enabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHighest
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        CustomVerticalSlider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            enabled = enabled,
            semanticsLabel = title,
            modifier = Modifier
                .height(160.dp)
                .width(40.dp),
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            thumbColor = MaterialTheme.colorScheme.onPrimary
        )

        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else DisabledAlpha),
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
private fun CustomVerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    semanticsLabel: String,
    modifier: Modifier = Modifier,
    activeTrackColor: Color,
    inactiveTrackColor: Color,
    thumbColor: Color
) {
    val density = LocalDensity.current
    val hapticFeedback = LocalHapticFeedback.current
    val view = LocalView.current
    val thumbSize = 24.dp
    val thumbSizePx = with(density) { thumbSize.toPx() }
    val thumbRadiusPx = thumbSizePx / 2f
    val verticalPadding = 4.dp
    val verticalPaddingPx = with(density) { verticalPadding.toPx() }
    val normalizedValue = (
        (value - valueRange.start) / (valueRange.endInclusive - valueRange.start)
        ).coerceIn(0f, 1f)

    var lastHapticStep by remember { mutableIntStateOf(-1) }
    var isInteracting by remember { mutableStateOf(false) }
    var dragNormalizedValue by remember { mutableFloatStateOf(normalizedValue) }
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

    LaunchedEffect(normalizedValue, isInteracting) {
        if (!isInteracting) dragNormalizedValue = normalizedValue
    }

    val starShape = remember { RoundedStarShape(sides = 8, curve = 0.1) }
    val thumbPath = remember(thumbSizePx, starShape, density) {
        when (val outline = starShape.createOutline(Size(thumbSizePx, thumbSizePx), LayoutDirection.Ltr, density)) {
            is Outline.Generic -> outline.path
            is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        }
    }

    val actualActiveTrackColor = if (enabled) activeTrackColor else activeTrackColor.copy(alpha = 0.3f)
    val actualThumbColor = if (enabled) thumbColor else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = semanticsLabel
            progressBarRangeInfo = ProgressBarRangeInfo(
                current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                range = valueRange.start..valueRange.endInclusive,
                steps = 0
            )
            if (enabled) {
                setProgress { requested ->
                    latestOnValueChange(requested.coerceIn(valueRange.start, valueRange.endInclusive))
                    latestOnValueChangeFinished()
                    true
                }
            }
        },
        contentAlignment = Alignment.Center
    ) {
        val heightPx = with(density) { 160.dp.toPx() }
        val trackHeight = (heightPx - thumbSizePx - verticalPaddingPx * 2f).coerceAtLeast(1f)
        val displayNormalizedValue = if (isInteracting) dragNormalizedValue else normalizedValue
        val thumbCenterY = heightPx - verticalPaddingPx - thumbRadiusPx -
            displayNormalizedValue * trackHeight

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(percent = 50))
                .pointerInput(enabled, valueRange, trackHeight, heightPx) {
                    if (!enabled) return@pointerInput

                    fun dispatchValue(touchY: Float, forceHaptic: Boolean = false) {
                        val trackTopY = verticalPaddingPx + thumbRadiusPx
                        val relativeY = (touchY - trackTopY).coerceIn(0f, trackHeight)
                        val newNormalized = 1f - relativeY / trackHeight
                        dragNormalizedValue = newNormalized
                        val newValue = valueRange.start +
                            newNormalized * (valueRange.endInclusive - valueRange.start)
                        latestOnValueChange(newValue)

                        val hapticStep = (newNormalized * 50f).roundToInt()
                        if (forceHaptic || hapticStep != lastHapticStep) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastHapticStep = hapticStep
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        isInteracting = true
                        down.consume()
                        dispatchValue(down.position.y, forceHaptic = true)
                        var activePointerId = down.id

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pointerChange = event.changes.firstOrNull { it.id == activePointerId }
                                    ?: event.changes.firstOrNull { it.pressed }
                                        ?.also { activePointerId = it.id }
                                    ?: break
                                pointerChange.consume()
                                if (!pointerChange.pressed) break
                                if (pointerChange.position.y != pointerChange.previousPosition.y) {
                                    dispatchValue(pointerChange.position.y)
                                }
                            }
                        } finally {
                            isInteracting = false
                            view.parent?.requestDisallowInterceptTouchEvent(false)
                            latestOnValueChangeFinished()
                        }
                    }
                }
        ) {
            val centerX = size.width / 2f
            val trackWidth = size.width
            drawRoundRect(
                color = inactiveTrackColor,
                size = Size(trackWidth, size.height),
                cornerRadius = CornerRadius(trackWidth / 2f)
            )
            drawCircle(
                color = actualActiveTrackColor,
                radius = trackWidth / 2f,
                center = Offset(centerX, thumbCenterY)
            )
            clipRect(
                left = 0f,
                top = thumbCenterY,
                right = trackWidth,
                bottom = size.height
            ) {
                drawRoundRect(
                    color = actualActiveTrackColor,
                    size = Size(trackWidth, size.height),
                    cornerRadius = CornerRadius(trackWidth / 2f)
                )
            }

            translate(left = centerX - thumbRadiusPx, top = thumbCenterY - thumbRadiusPx) {
                rotate(
                    degrees = displayNormalizedValue * 360f,
                    pivot = Offset(thumbRadiusPx, thumbRadiusPx)
                ) {
                    drawPath(path = thumbPath, color = actualThumbColor)
                }
            }
        }
    }
}

private class RoundedStarShape(
    private val sides: Int,
    private val curve: Double = 0.09,
    rotation: Float = 0f,
    iterations: Int = 360
) : Shape {
    private val steps = (2 * PI) / min(iterations, 360)
    private val rotationDegree = (PI / 180) * rotation

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline = Outline.Generic(Path().apply {
        val radius = min(size.height, size.width) * 0.4 * mapRange(1.0, 0.0, 0.5, 1.0, curve)
        val centerX = size.width * 0.5f
        val centerY = size.height * 0.5f

        fun pointAt(t: Double): Pair<Float, Float> {
            val x = radius * (cos(t - rotationDegree) * (1 + curve * cos(sides * t)))
            val y = radius * (sin(t - rotationDegree) * (1 + curve * cos(sides * t)))
            return (x + centerX).toFloat() to (y + centerY).toFloat()
        }

        val (startX, startY) = pointAt(0.0)
        moveTo(startX, startY)
        var t = steps
        while (t < 2 * PI) {
            val (x, y) = pointAt(t)
            lineTo(x, y)
            t += steps
        }
        close()
    })

    private fun mapRange(a: Double, b: Double, c: Double, d: Double, x: Double): Double =
        (x - a) / (b - a) * (d - c) + c
}
