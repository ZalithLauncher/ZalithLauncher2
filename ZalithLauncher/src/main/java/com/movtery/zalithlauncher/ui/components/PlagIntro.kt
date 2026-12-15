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

package com.movtery.zalithlauncher.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.animation.SwapTimeline
import kotlinx.coroutines.delay

/** State of the opening video */
object PlagIntro {
    /**
     * true once the video was handled (played, or left out) during this app process, so it is not repeated when the
     * activity is created again (a turn of the screen, for example)
     */
    @Volatile
    var handledInProcess = false

    /**
     * true when the video really plays during this app process. The entry screen ([TokitoEntryOverlay]) uses it to go
     * straight to the launcher after the video when there is an account: the video is the loading screen, and the
     * launcher comes right after it, with no second splash (logo, name and welcome) in between.
     */
    @Volatile
    var played = false

    /**
     * The longest time the video can hold the launcher. It is 4.5 seconds long, so this is only for a video that
     * cannot play: it must never block anybody.
     */
    const val HARD_LIMIT_MS = 7000L
}

/**
 * Plag Launcher: the opening video ("Plag Launcher Studios", 4.5 seconds, with sound), the loading screen of the
 * launcher. It plays over everything the first time the launcher opens in a process, before the entry screen
 * ([TokitoEntryOverlay] waits for it), and a tap on the screen (or the back button) skips it.
 *
 * It is left out when the player turned it off and when the animations of the launcher are off. The launcher keeps loading under the video, so it costs no extra waiting.
 */
@Composable
fun PlagIntroOverlay() {
    var visible by remember {
        val show = !PlagIntro.handledInProcess &&
            AllSettings.plagIntroVideo.getValue() &&
            !SwapTimeline.isSwapClosed()
        PlagIntro.handledInProcess = true
        if (show) PlagIntro.played = true
        mutableStateOf(show)
    }

    if (visible) {
        PlagIntroStage(onDone = { visible = false })
    } else {
        LaunchedEffect(Unit) {
            TokitoEntry.introFinished.value = true
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PlagIntroStage(onDone: () -> Unit) {
    val context = LocalContext.current
    val uri = remember { Uri.parse("android.resource://${context.packageName}/${R.raw.plag_intro}") }
    val sound = AllSettings.plagIntroSound.state
    val fade = remember { Animatable(1f) }
    var leaving by remember { mutableStateOf(false) }

    //a video that cannot play (or that never ends) must not hold the launcher
    LaunchedEffect(Unit) {
        delay(PlagIntro.HARD_LIMIT_MS)
        leaving = true
    }

    LaunchedEffect(leaving) {
        if (!leaving) return@LaunchedEffect
        //the entry screen starts while the video fades out, so there is no empty moment between them
        TokitoEntry.introFinished.value = true
        fade.animateTo(0f, tween(durationMillis = 260))
        onDone()
    }

    BackHandler(enabled = !leaving) {
        leaving = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(Color.Black)
    ) {
        VideoPlayer(
            videoUri = uri,
            modifier = Modifier.fillMaxSize(),
            autoPlay = true,
            loop = false,
            muted = !sound,
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT,
            onEnded = { leaving = true }
        )
        //on top of the video, so the tap never goes to the player
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { leaving = true }
        )
    }
}
