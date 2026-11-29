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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun WavyMusicSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    trackHeight: Dp = 6.dp,
    thumbRadius: Dp = 8.dp,
    activeTrackColor: Color = MaterialTheme.colorScheme.primary,
    inactiveTrackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    thumbColor: Color = MaterialTheme.colorScheme.primary,
    waveAmplitudeWhenPlaying: Dp = 3.dp,
    waveLength: Dp = 80.dp,
    waveAnimationDuration: Int = 2000,
    isPlaying: Boolean = true,
    thumbLineHeightWhenInteracting: Dp = 24.dp,
    semanticsLabel: String? = null,
    semanticsProgressStep: Float = 0.01f
) {
    var isInteracting by remember { mutableStateOf(false) }

    val thumbInteractionFraction by animateFloatAsState(
        targetValue = if (isInteracting) 1f else 0f,
        animationSpec = tween(250, easing = FastOutSlowInEasing),
        label = "ThumbInteractionAnim"
    )
    val shouldShowWave = enabled && isPlaying && !isInteracting
    val animatedWaveAmplitude by animateDpAsState(
        targetValue = if (shouldShowWave) waveAmplitudeWhenPlaying else 0.dp,
        animationSpec = tween(300, easing = FastOutSlowInEasing),
        label = "WaveAmplitudeAnim"
    )

    val phaseShiftAnim = remember { Animatable(0f) }
    val phaseShift = phaseShiftAnim.value
    LaunchedEffect(shouldShowWave, waveAnimationDuration) {
        if (shouldShowWave && waveAnimationDuration > 0) {
            val fullRotation = (2 * PI).toFloat()
            while (true) {
                val start = (phaseShiftAnim.value % fullRotation).let {
                    if (it < 0f) it + fullRotation else it
                }
                phaseShiftAnim.snapTo(start)
                phaseShiftAnim.animateTo(
                    targetValue = start + fullRotation,
                    animationSpec = tween(waveAnimationDuration, easing = LinearEasing)
                )
            }
        }
    }

    val trackHeightPx = with(LocalDensity.current) { trackHeight.toPx() }
    val thumbRadiusPx = with(LocalDensity.current) { thumbRadius.toPx() }
    val waveAmplitudePx = with(LocalDensity.current) { animatedWaveAmplitude.toPx() }
    val waveLengthPx = with(LocalDensity.current) { waveLength.toPx() }
    val waveFrequency = if (waveLengthPx > 0f) ((2 * PI) / waveLengthPx).toFloat() else 0f
    val thumbLineHeightPx = with(LocalDensity.current) { thumbLineHeightWhenInteracting.toPx() }
    val thumbGapPx = with(LocalDensity.current) { 4.dp.toPx() }
    val wavePath = remember { Path() }
    val sliderVisualHeight = remember(trackHeight, thumbRadius, thumbLineHeightWhenInteracting) {
        max(trackHeight * 2, max(thumbRadius * 2, thumbLineHeightWhenInteracting) + 8.dp)
    }

    val hapticFeedback = LocalHapticFeedback.current
    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val range = valueRange.endInclusive - valueRange.start
    val normalizedValue = if (range == 0f) {
        0f
    } else {
        ((clampedValue - valueRange.start) / range).coerceIn(0f, 1f)
    }
    val safeSemanticsStep = semanticsProgressStep.coerceIn(0.005f, 0.25f)
    val semanticNormalizedValue = (normalizedValue / safeSemanticsStep).roundToInt() * safeSemanticsStep
    val semanticSliderValue = valueRange.start + semanticNormalizedValue.coerceIn(0f, 1f) * range

    Box(modifier = modifier.clipToBounds()) {
        val lastHapticStep = remember { mutableIntStateOf(-1) }
        val latestOnValueChange by rememberUpdatedState(onValueChange)
        val latestOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
        val view = LocalView.current

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(sliderVisualHeight)
                .clearAndSetSemantics {
                    if (!semanticsLabel.isNullOrBlank()) contentDescription = semanticsLabel
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = semanticSliderValue,
                        range = valueRange.start..valueRange.endInclusive,
                        steps = 0
                    )
                    if (enabled) {
                        setProgress { requested ->
                            latestOnValueChange(requested.coerceIn(valueRange.start, valueRange.endInclusive))
                            latestOnValueChangeFinished?.invoke()
                            true
                        }
                    }
                }
                .pointerInput(enabled, valueRange.start, valueRange.endInclusive, thumbRadiusPx) {
                    if (!enabled) return@pointerInput

                    fun dispatchValue(rawX: Float, forceHaptic: Boolean = false) {
                        val trackWidth = (size.width - thumbRadiusPx * 2f).coerceAtLeast(1f)
                        val normalizedNew = ((rawX - thumbRadiusPx) / trackWidth).coerceIn(0f, 1f)
                        val newValue = valueRange.start + normalizedNew * range
                        latestOnValueChange(newValue)

                        val currentStep = (normalizedNew * 50f).roundToInt()
                        if (forceHaptic || currentStep != lastHapticStep.intValue) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            lastHapticStep.intValue = currentStep
                        }
                    }

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        isInteracting = true
                        down.consume()
                        dispatchValue(down.position.x, forceHaptic = true)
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
                                if (pointerChange.position.x != pointerChange.previousPosition.x) {
                                    dispatchValue(pointerChange.position.x)
                                }
                            }
                        } finally {
                            isInteracting = false
                            view.parent?.requestDisallowInterceptTouchEvent(false)
                            latestOnValueChangeFinished?.invoke()
                        }
                    }
                }
        )

        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(sliderVisualHeight)
                .drawWithCache {
                    val canvasWidth = size.width
                    val centerY = size.height / 2f
                    val trackStart = thumbRadiusPx
                    val trackEnd = canvasWidth - thumbRadiusPx
                    val trackWidth = (trackEnd - trackStart).coerceAtLeast(0f)

                    onDrawWithContent {
                        val progressEnd = trackStart + trackWidth * normalizedValue
                        if (progressEnd < trackEnd) {
                            drawLine(
                                color = inactiveTrackColor,
                                start = Offset(progressEnd, centerY),
                                end = Offset(trackEnd, centerY),
                                strokeWidth = trackHeightPx,
                                cap = StrokeCap.Round
                            )
                        }

                        if (normalizedValue > 0f) {
                            val activeTrackEnd = progressEnd - thumbGapPx * thumbInteractionFraction
                            if (waveAmplitudePx > 0.01f && waveFrequency > 0f) {
                                wavePath.reset()
                                val waveEnd = activeTrackEnd.coerceAtLeast(trackStart)
                                if (waveEnd > trackStart) {
                                    val periodPx = ((2 * PI) / waveFrequency).toFloat()
                                    val waveStep = (periodPx / 20f)
                                        .coerceAtLeast(1.2f)
                                        .coerceAtMost(trackHeightPx)

                                    fun yAt(x: Float): Float {
                                        val sine = sin(waveFrequency * x + phaseShift)
                                        return (centerY + waveAmplitudePx * sine).coerceIn(
                                            centerY - waveAmplitudePx - trackHeightPx / 2f,
                                            centerY + waveAmplitudePx + trackHeightPx / 2f
                                        )
                                    }

                                    var previousX = trackStart
                                    var previousY = yAt(previousX)
                                    wavePath.moveTo(previousX, previousY)
                                    var x = previousX + waveStep
                                    while (x < waveEnd) {
                                        val y = yAt(x)
                                        wavePath.quadraticTo(
                                            previousX,
                                            previousY,
                                            (previousX + x) * 0.5f,
                                            (previousY + y) * 0.5f
                                        )
                                        previousX = x
                                        previousY = y
                                        x += waveStep
                                    }
                                    wavePath.quadraticTo(previousX, previousY, waveEnd, yAt(waveEnd))
                                    drawPath(
                                        path = wavePath,
                                        color = activeTrackColor,
                                        style = Stroke(
                                            width = trackHeightPx,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                            miter = 1f
                                        )
                                    )
                                }
                            } else if (activeTrackEnd > trackStart) {
                                drawLine(
                                    color = activeTrackColor,
                                    start = Offset(trackStart, centerY),
                                    end = Offset(activeTrackEnd, centerY),
                                    strokeWidth = trackHeightPx,
                                    cap = StrokeCap.Round
                                )
                            }
                        }

                        val thumbWidth = lerp(
                            thumbRadiusPx * 2f,
                            trackHeightPx * 1.2f,
                            thumbInteractionFraction
                        )
                        val thumbHeight = lerp(
                            thumbRadiusPx * 2f,
                            thumbLineHeightPx,
                            thumbInteractionFraction
                        )
                        drawRoundRect(
                            color = thumbColor,
                            topLeft = Offset(progressEnd - thumbWidth / 2f, centerY - thumbHeight / 2f),
                            size = Size(thumbWidth, thumbHeight),
                            cornerRadius = CornerRadius(thumbWidth / 2f)
                        )
                    }
                }
        )
    }
}
