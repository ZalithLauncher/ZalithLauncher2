/*
 * Tokito Launcher
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com>, the Tokito Launcher creators and contributors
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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.tokito.TokiAuthLicense
import com.movtery.zalithlauncher.tokito.TokitoMaintenance
import com.movtery.zalithlauncher.tokito.TokitoMaintenanceState
import com.movtery.zalithlauncher.ui.components.pixel.NeonButton
import com.movtery.zalithlauncher.ui.components.pixel.NeonText
import com.movtery.zalithlauncher.ui.components.pixel.NeonTextSize
import com.movtery.zalithlauncher.ui.components.pixel.PixelTones
import com.movtery.zalithlauncher.ui.theme.NeonLights
import com.movtery.zalithlauncher.ui.theme.PlagCorners
import com.movtery.zalithlauncher.ui.theme.neonGlass

//the maintenance screen is all red, bright on a very dark red, so it is read at the first look (it does not follow the theme)
private val MaintenanceBg = Color(0xFF12070A)
private val MaintenanceInk = Color(0xFF2B0A10)
private val MaintenanceRed = Color(0xFFFF4B55)
private val MaintenanceRedLight = Color(0xFFFF9AA0)
private val MaintenanceRedDeep = Color(0xFFC4151F)
private val MaintenanceText = Color(0xFFFFEEEF)

/**
 * Plag Launcher: puts the launcher in maintenance. While the maintenance mode is on, [content] (the whole launcher) is not
 * even composed: the red maintenance screen takes its place and the button closes the app. A phone with the admin license of
 * TokiAuth (the creators) keeps the launcher and sees a small red note on the top.
 *
 * @param onExit closes the app
 */
@Composable
fun TokitoMaintenanceHost(
    onExit: () -> Unit,
    content: @Composable () -> Unit
) {
    val state by TokitoMaintenance.state.collectAsStateWithLifecycle()
    val licenseChanges by TokiAuthLicense.changes.collectAsStateWithLifecycle()
    val admin = remember(state.active, licenseChanges) { state.active && TokiAuthLicense.hasAdmin() }
    if (state.active && !admin) {
        TokitoMaintenanceScreen(state = state, onExit = onExit)
    } else {
        content()
        if (state.active) MaintenanceAdminNote()
    }
}

/** The screen of the maintenance mode: red glass, the message of the creators, a red warning sign and the button that closes the app */
@Composable
fun TokitoMaintenanceScreen(
    state: TokitoMaintenanceState,
    onExit: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    //the back button closes the app too
    BackHandler(onBack = onExit)

    val title = state.title.ifBlank { stringResource(R.string.maintenance_title_default) }
    val message = state.message.ifBlank { stringResource(R.string.maintenance_message_default) }
    val link = state.url

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaintenanceBg)
            .drawBehind {
                //a red light that falls from the top of the screen
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(MaintenanceRed.copy(alpha = 0.22f), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.7f
                    )
                )
            }
            //nothing that is under the screen can be touched
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            }
    ) {
        val screenHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = screenHeight)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(10.dp)
                    .neonGlass(
                        shape = RoundedCornerShape(PlagCorners.of(20.dp)),
                        lights = NeonLights(main = MaintenanceRed, second = MaintenanceRedDeep),
                        glow = 9.dp,
                        line = 2.dp,
                        fillAlpha = 0.97f,
                        ink = MaintenanceInk,
                        solid = true
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NeonText(
                    text = stringResource(R.string.maintenance_label),
                    color = MaintenanceRed,
                    size = NeonTextSize.NORMAL
                )
                NeonText(
                    text = title,
                    color = Color.White,
                    size = NeonTextSize.TITLE,
                    maxLines = 3,
                    textAlign = TextAlign.Center
                )
                RedLine()
                NeonText(
                    text = message,
                    color = MaintenanceText,
                    size = NeonTextSize.NORMAL,
                    maxLines = 16,
                    textAlign = TextAlign.Center
                )
                if (state.offline) {
                    NeonText(
                        text = stringResource(R.string.maintenance_offline),
                        color = MaintenanceRedLight,
                        size = NeonTextSize.SMALL,
                        maxLines = 4,
                        textAlign = TextAlign.Center
                    )
                }
                //the sign of the warning, under the text
                RedSignal(modifier = Modifier.size(76.dp))
                if (link != null) {
                    NeonButton(
                        text = stringResource(R.string.tokito_notice_open),
                        onClick = { runCatching { uriHandler.openUri(link) } },
                        modifier = Modifier.fillMaxWidth(),
                        tone = PixelTones.Red
                    )
                }
                NeonButton(
                    text = stringResource(R.string.maintenance_understood),
                    onClick = onExit,
                    modifier = Modifier.fillMaxWidth(),
                    tone = PixelTones.Red,
                    size = NeonTextSize.NORMAL,
                    selected = true
                )
            }
        }
    }
}

/** A thin red line of light that fades at both ends */
@Composable
private fun RedLine() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(2.dp)
            .drawBehind {
                val line = Brush.horizontalGradient(
                    listOf(Color.Transparent, MaintenanceRed, MaintenanceRedLight, MaintenanceRed, Color.Transparent)
                )
                drawRect(brush = line, topLeft = Offset(0f, -2.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 6.dp.toPx()), alpha = 0.2f)
                drawRect(brush = line)
            }
    )
}

/** A red warning sign (a triangle with an exclamation mark) whose glow beats slowly */
@Composable
private fun RedSignal(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "maintenance-signal")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse"
    )
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val triangle = Path().apply {
            moveTo(w * 0.5f, h * 0.10f)
            lineTo(w * 0.95f, h * 0.88f)
            lineTo(w * 0.05f, h * 0.88f)
            close()
        }
        //the glow: wide and faint lines of the same red, from far to near
        for (step in 3 downTo 1) {
            drawPath(
                path = triangle,
                color = MaintenanceRed.copy(alpha = 0.10f * (4 - step) * pulse),
                style = Stroke(width = 6.dp.toPx() + step * 5.dp.toPx(), join = StrokeJoin.Round)
            )
        }
        drawPath(
            path = triangle,
            brush = Brush.verticalGradient(
                listOf(MaintenanceRedLight.copy(alpha = 0.28f), MaintenanceRedDeep.copy(alpha = 0.60f))
            )
        )
        drawPath(
            path = triangle,
            color = MaintenanceRed,
            style = Stroke(width = 4.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round)
        )
        //the exclamation mark
        drawLine(
            color = Color.White,
            start = Offset(w * 0.5f, h * 0.38f),
            end = Offset(w * 0.5f, h * 0.62f),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(color = Color.White, radius = 3.2.dp.toPx(), center = Offset(w * 0.5f, h * 0.74f))
    }
}

/** What the creators see while the maintenance mode is on for the players: a small red note on the top (it does not take touches) */
@Composable
private fun MaintenanceAdminNote() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = 4.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .background(Color(0xE6A3111B), RoundedCornerShape(50))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            NeonText(
                text = stringResource(R.string.maintenance_admin_chip),
                color = Color.White,
                size = NeonTextSize.MICRO
            )
        }
    }
}
