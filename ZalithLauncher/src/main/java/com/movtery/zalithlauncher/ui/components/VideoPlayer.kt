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

package com.movtery.zalithlauncher.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.net.Uri
import android.view.LayoutInflater
import android.view.TextureView
import android.view.View
import androidx.annotation.FloatRange
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.TokitoPerf

/**
 * 简单的沉浸式视频播放层
 * @param autoPlay 准备好后，是否立即播放视频
 * @param loop 是否循环播放视频
 * @param muted 是否开启静音
 * @param volume 音量
 * @param colorAdjust Plag Launcher: the video of the background gets the saturation, brightness and contrast sliders of the settings
 * @param useSurfaceView Plag OverFix: draws the video on a SurfaceView (the screen compositor shows it, the frames never wait for the
 *  main thread and the GPU of the app does no work for it). It cannot be blurred, tinted or faded by its parent, so it is for the
 *  opening video and for the wallpaper without blur and color changes. The default is the TextureView.
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayer(
    videoUri: Uri,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true,
    loop: Boolean = true,
    muted: Boolean = true,
    @FloatRange(from = 0.0, to = 1.0) volume: Float = if (muted) 0.0f else 1.0f,
    resizeMode: Int = AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
    refreshTrigger: Any? = null,
    colorAdjust: Boolean = false,
    useSurfaceView: Boolean = false,
    preparedPlayer: ExoPlayer? = null,
    onEnded: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val player = remember(preparedPlayer) {
        if (preparedPlayer != null) return@remember preparedPlayer
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true) //开启解码器 fallback

        ExoPlayer.Builder(context, renderersFactory).build().apply {
            val audioAttr = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            setAudioAttributes(audioAttr, false)

            this.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            this.volume = volume
            //Plag Launcher: lighter video. It never asks the screen to change its refresh rate (a 30 FPS wallpaper pulled the
            //whole launcher down to 60 Hz or less), and a muted video does not decode its sound at all
            setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF)
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, volume <= 0f)
                .build()
        }
    }

    val playerView = remember(useSurfaceView) {
        val layout = if (useSurfaceView) R.layout.player_surface_view else R.layout.player_texture_view
        val playerView = LayoutInflater.from(context)
            .inflate(layout, null) as PlayerView

        playerView.apply {
            this.player = player
            this.resizeMode = resizeMode
        }
    }

    LaunchedEffect(videoUri, refreshTrigger, preparedPlayer) {
        if (preparedPlayer == null) {
            val mediaItem = MediaItem.fromUri(videoUri)
            player.setMediaItem(mediaItem)
            player.prepare()
        }
    }

    //Plag Launcher: the video stops on its frame only at the lightest level of the adaptive launcher (see PlagFluid)
    val lightOn = TokitoPerf.pauseVideo()
    LaunchedEffect(autoPlay, lightOn) {
        player.playWhenReady = autoPlay && !lightOn
    }

    LaunchedEffect(loop) {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    //Plag Launcher: tells when the video ended, or when it could not play at all (the opening video needs it)
    val endedCallback by rememberUpdatedState(onEnded)
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) endedCallback?.invoke()
            }

            override fun onPlayerError(error: PlaybackException) {
                endedCallback?.invoke()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(muted, volume) {
        player.volume = volume
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, volume <= 0f)
            .build()
    }

    //Plag Launcher: saturation, brightness and contrast of the background (a filter on the layer of the video, no extra pass
    //while the three sliders are in the middle)
    if (colorAdjust) {
        val saturation = AllSettings.backgroundSaturation.state
        val brightness = AllSettings.backgroundBrightness.state
        val contrast = AllSettings.backgroundContrast.state
        LaunchedEffect(saturation, brightness, contrast, playerView) {
            val surface = playerView.videoSurfaceView
            if (surface is TextureView) {
                val values = BackgroundLook.values(saturation, brightness, contrast)
                val paint = values?.let { Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(it)) } }
                surface.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    player.playWhenReady = autoPlay && !TokitoPerf.pauseVideo()
                }
                Lifecycle.Event.ON_STOP -> {
                    player.playWhenReady = false
                }
                else -> {}
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    key(playerView) {
        AndroidView(
            factory = { playerView },
            modifier = modifier.fillMaxSize()
        )
    }
}