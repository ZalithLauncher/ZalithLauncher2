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

package com.movtery.zalithlauncher.ui.screens.game.elements

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.game.launch.FpsGovernorState
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.FpsDisplayMode
import com.movtery.zalithlauncher.tokito.PlagStats
import com.movtery.zalithlauncher.ui.components.FloatingBall
import com.movtery.zalithlauncher.ui.components.FpsColoredText
import com.movtery.zalithlauncher.ui.components.FpsRed
import com.movtery.zalithlauncher.ui.theme.FpsLight
import com.movtery.zalithlauncher.ui.theme.NeonHexagon
import com.movtery.zalithlauncher.ui.theme.NeonLight
import com.movtery.zalithlauncher.ui.theme.PlagCorners
import com.movtery.zalithlauncher.ui.theme.heatLightColor
import com.movtery.zalithlauncher.ui.theme.loadLightColor
import com.movtery.zalithlauncher.ui.theme.neonGlass
import com.movtery.zalithlauncher.ui.theme.rememberNeonLights
import com.movtery.zalithlauncher.ui.theme.reserveLightColor
import com.movtery.zalithlauncher.ui.theme.sparkleGlowStroke
import com.movtery.zalithlauncher.ui.theme.sparklePath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/*
 * Plag Launcher: the three pieces that float over the game, all of them neon glass (see NeonKit.kt):
 *
 * - the menu ball: a hexagon with a spark inside (it turns a quarter when the menu is open);
 * - the FPS bubble: the FPS in white, and a light beside it that has the color of the level
 *   (10 FPS is red, then orange, yellow, green, cyan, and rainbow from 100 FPS);
 * - the side panel: RAM, battery, CPU, GPU and temperature, each one with its own light.
 *
 * Each one can be dragged by itself, and the game menu has the switches for them.
 */

/** Room around a neon piece for its glow: the floating box clips what is outside of it, so the glow must fit inside */
private val GlowPad = 7.dp

/** How often the numbers of the side panel are read */
private const val STATS_INTERVAL_MS = 1500L

@Composable
fun DraggableGameBall(
    position: Offset,
    onPositionChanged: (Offset) -> Unit,
    onSavePos: () -> Unit,
    opened: Boolean,
    alpha: Float = 1f,
    onClick: () -> Unit = {}
) {
    FloatingBall(
        modifier = Modifier.focusProperties {
            canFocus = false
        },
        position = position,
        onPositionChanged = onPositionChanged,
        onSavePos = onSavePos,
        onClick = onClick,
        alpha = alpha,
        color = Color.Transparent,
        shape = RectangleShape
    ) {
        MenuBallContent(opened = opened)
    }
}

/** The bubble of the FPS: beside the menu ball when it has no place of its own yet */
@Composable
fun DraggableFpsBall(
    position: Offset,
    onPositionChanged: (Offset) -> Unit,
    onSavePos: () -> Unit,
    gameFps: () -> Int,
    fpsDisplayMode: FpsDisplayMode,
    fpsHistory: () -> List<Int>,
    fpsMax: () -> Int,
    fpsMin: () -> Int,
    alpha: Float = 1f
) {
    val density = LocalDensity.current
    FloatingBall(
        modifier = Modifier.focusProperties {
            canFocus = false
        },
        position = position,
        onPositionChanged = onPositionChanged,
        onSavePos = onSavePos,
        alpha = alpha,
        color = Color.Transparent,
        shape = RectangleShape,
        defaultPosition = { parentWidth, _, _, _ ->
            //the menu ball starts at the top center: this one starts right beside it
            Offset(parentWidth / 2f + with(density) { 36.dp.toPx() }, with(density) { 2.dp.toPx() })
        }
    ) {
        FpsBallContent(
            fps = gameFps(),
            fpsDisplayMode = fpsDisplayMode,
            fpsHistory = fpsHistory,
            fpsMax = fpsMax,
            fpsMin = fpsMin
        )
    }
}

/** The side panel: it starts on the left edge of the screen, under the top row */
@Composable
fun DraggableStatsPanel(
    position: Offset,
    onPositionChanged: (Offset) -> Unit,
    onSavePos: () -> Unit,
    alpha: Float = 1f
) {
    val showRam = AllSettings.statsRam.state
    val showBattery = AllSettings.statsBattery.state
    val showCpu = AllSettings.statsCpu.state
    val showGpu = AllSettings.statsGpu.state
    val showTemp = AllSettings.statsTemp.state
    if (showRam || showBattery || showCpu || showGpu || showTemp) {
        val density = LocalDensity.current
        val sample by rememberPlagStats()
        FloatingBall(
            modifier = Modifier.focusProperties {
                canFocus = false
            },
            position = position,
            onPositionChanged = onPositionChanged,
            onSavePos = onSavePos,
            alpha = alpha,
            color = Color.Transparent,
            shape = RectangleShape,
            defaultPosition = { _, _, _, _ ->
                Offset(with(density) { 4.dp.toPx() }, with(density) { 52.dp.toPx() })
            }
        ) {
            StatsPanelContent(
                sample = sample,
                showRam = showRam,
                showBattery = showBattery,
                showCpu = showCpu,
                showGpu = showGpu,
                showTemp = showTemp
            )
        }
    }
}

/** Reads the numbers of the phone while the panel is on the screen (and only then) */
@Composable
private fun rememberPlagStats(): State<PlagStats.Sample?> {
    val context = LocalContext.current
    return produceState<PlagStats.Sample?>(initialValue = null) {
        val sampler = withContext(Dispatchers.IO) { PlagStats.Sampler(context) }
        value = withContext(Dispatchers.IO) { sampler.read() }
        while (isActive) {
            delay(STATS_INTERVAL_MS)
            value = withContext(Dispatchers.IO) { sampler.read() }
        }
    }
}

// -------------------------------------------------------------------------------------------- menu ball

@Composable
private fun MenuBallContent(opened: Boolean) {
    val lights = rememberNeonLights()
    val spin by animateFloatAsState(
        targetValue = if (opened) 90f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "menu-ball-spin"
    )
    Box(modifier = Modifier.padding(GlowPad)) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 40.dp)
                .neonGlass(shape = NeonHexagon, lights = lights),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = spin }
            ) {
                val spark = sparklePath(center = center, radius = this.size.minDimension / 2f)
                drawPath(path = spark, color = lights.main.copy(alpha = 0.40f), style = sparkleGlowStroke(4.dp.toPx()))
                drawPath(path = spark, color = Color.White)
            }
        }
    }
}

// --------------------------------------------------------------------------------------------- FPS bubble

@Composable
private fun FpsBallContent(
    fps: Int,
    fpsDisplayMode: FpsDisplayMode,
    fpsHistory: () -> List<Int>,
    fpsMax: () -> Int,
    fpsMin: () -> Int
) {
    val lights = rememberNeonLights()
    val chart = fpsDisplayMode == FpsDisplayMode.CHART
    val shape = if (chart) RoundedCornerShape(PlagCorners.of(16.dp)) else RoundedCornerShape(percent = 50)
    Box(modifier = Modifier.padding(GlowPad)) {
        Row(
            modifier = Modifier
                .neonGlass(shape = shape, lights = lights)
                .padding(horizontal = if (chart) 8.dp else 10.dp, vertical = if (chart) 6.dp else 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            FpsLight(fps = fps, diameter = 11.dp)
            if (chart) {
                FpsChart(
                    history = fpsHistory(),
                    fpsMax = fpsMax(),
                    fpsMin = fpsMin()
                )
            } else {
                //the numbers stay white: the color of the FPS is the light beside them
                FpsColoredText(
                    modifier = Modifier.widthIn(min = 26.dp),
                    text = if (fps > 0) fps.toString() else "—",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                    textAlign = TextAlign.Center,
                    shadow = true
                )
                Text(
                    text = "FPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
            if (FpsGovernorState.danger) {
                //an old phone that is in danger gets a red warning sign
                Text(
                    text = "⚠",
                    style = MaterialTheme.typography.labelMedium,
                    color = FpsRed
                )
            }
        }
    }
}

// --------------------------------------------------------------------------------------------- side panel

@Composable
private fun StatsPanelContent(
    sample: PlagStats.Sample?,
    showRam: Boolean,
    showBattery: Boolean,
    showCpu: Boolean,
    showGpu: Boolean,
    showTemp: Boolean
) {
    val lights = rememberNeonLights()
    Box(modifier = Modifier.padding(GlowPad)) {
        Column(
            modifier = Modifier
                .neonGlass(shape = RoundedCornerShape(PlagCorners.of(14.dp)), lights = lights)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            if (showRam) {
                StatRow(
                    light = loadLightColor(sample?.ramPercent ?: PlagStats.UNKNOWN),
                    label = "RAM",
                    value = if (sample == null) DASH else "${gigabytes(sample.ramUsedMb)}/${gigabytes(sample.ramTotalMb)} GB"
                )
            }
            if (showBattery) {
                val percent = sample?.batteryPercent ?: PlagStats.UNKNOWN
                StatRow(
                    light = reserveLightColor(percent, sample?.charging == true),
                    label = "BAT",
                    value = if (percent < 0) DASH else "$percent%" + if (sample?.charging == true) " ⚡" else ""
                )
            }
            if (showCpu) {
                val percent = sample?.cpuPercent ?: PlagStats.UNKNOWN
                StatRow(
                    light = loadLightColor(percent),
                    label = "CPU",
                    value = if (percent < 0) DASH else "$percent%"
                )
            }
            if (showGpu) {
                val percent = sample?.gpuPercent ?: PlagStats.UNKNOWN
                val mhz = sample?.gpuMhz ?: PlagStats.UNKNOWN
                StatRow(
                    light = loadLightColor(percent),
                    label = "GPU",
                    value = when {
                        percent >= 0 -> "$percent%"
                        mhz >= 0 -> "$mhz MHz"
                        else -> DASH
                    }
                )
            }
            if (showTemp) {
                val celsius = sample?.tempC ?: Float.NaN
                val processor = sample?.tempIsProcessor == true
                StatRow(
                    light = heatLightColor(
                        celsius = celsius,
                        warm = if (processor) 60f else 38f,
                        hot = if (processor) 75f else 43f
                    ),
                    label = "TEMP",
                    value = if (celsius.isNaN()) DASH else "${celsius.roundToInt()}°C"
                )
            }
        }
    }
}

private const val DASH = "—"

private fun gigabytes(megabytes: Int): String = String.format(Locale.getDefault(), "%.1f", megabytes / 1024f)

@Composable
private fun StatRow(
    light: Color,
    label: String,
    value: String
) {
    val shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1.5f), 4f)
    val base: TextStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp, shadow = shadow)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        NeonLight(color = light, diameter = 6.dp, glowPad = 3.dp)
        Text(
            modifier = Modifier.widthIn(min = 30.dp),
            text = label,
            style = base,
            color = Color.White.copy(alpha = 0.65f)
        )
        Text(
            modifier = Modifier.widthIn(min = 58.dp),
            text = value,
            style = base.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            textAlign = TextAlign.End
        )
    }
}
