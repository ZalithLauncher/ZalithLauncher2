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

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlayState
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlaybackState
import com.movtery.zalithlauncher.note_weaver.audio.SongTimeline
import kotlin.math.abs
import kotlin.math.ceil

/** 非负模 12（半音位归属） */
private fun floorMod12(value: Int): Int = ((value % 12) + 12) % 12

/** 滚动密度 */
private val FALL_TICK_SIZE = 32.dp
private val NOTE_SIZE = 16.dp

/** 命中绽放时长（放大 + 旋转 + 淡出） */
private const val HIT_DURATION_MS = 350L
private const val HIT_FRAMES = HIT_DURATION_MS * SongTimeline.OUTPUT_RATE / 1000L

/** 原版 16 种音色的音符配色 */
private val VANILLA_INSTRUMENT_COLORS = intArrayOf(
    0x00468C, // Harp
    0x226E2D, // Double Bass
    0x9C4D4F, // Bass Drum
    0x9C9C00, // Snare Drum
    0x7C3E7A, // Click
    0x672D1F, // Guitar
    0x9C953F, // Flute
    0x9C009C, // Bell
    0x366F7C, // Chime
    0x9C9C9C, // Xylophone
    0x00709C, // Vibraphone
    0x9C0A0E, // Cow Bell
    0x9C3B0F, // Didgeridoo
    0x009C00, // Bit
    0x9C003B, // Banjo
    0x3C3C3C, // Pling
)

/** 自定义音色按序循环使用的 18 种配色 */
private val CUSTOM_INSTRUMENT_COLORS = intArrayOf(
    0xD76A03, 0x63B116, 0xD72F3E, 0x00B2B1, 0xA6009A, 0x007AC7,
    0xC1446C, 0x51D757, 0x8000C7, 0xAD9400, 0xC1007F, 0x0AC76C,
    0xC66369, 0x6B6B6C, 0x6CC534, 0x5847D7, 0x6CAC6B, 0x77286C,
)

/** 像素画资源按原始分辨率解码，不随密度缩放 */
fun decodePixelArt(resources: Resources, id: Int): ImageBitmap =
    BitmapFactory.decodeResource(
        resources,
        id,
        BitmapFactory.Options().apply { inScaled = false }
    ).asImageBitmap()


@Composable
fun NoteWeaverFallStage(
    timeline: SongTimeline?,
    playback: NbsPlaybackState,
    modifier: Modifier = Modifier,
    basicAlpha: Float = 0.85f,
) {
    val resources = LocalResources.current
    val noteImage = remember(resources) { decodePixelArt(resources, R.drawable.img_note) }
    val density = LocalDensity.current
    val tickSizePx = with(density) { FALL_TICK_SIZE.toPx() }
    val noteSizePx = with(density) { NOTE_SIZE.toPx() }
    val trackRange = remember(timeline) { timeline?.let(::fallTrackRange) ?: (0..23) }
    val tintCache = remember { HashMap<Int, ColorFilter>() }
    val clock = remember { FallClock() }

    // 每帧驱动重绘；绘制读取的时间线与播放状态变化时同样触发重绘
    var frameNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos { frameNanos = it }
    }

    if (timeline == null) return

    Canvas(modifier) {
        val nowFrames = clock.sync(playback, timeline, frameNanos)
        val nowTick = tickFloat(timeline, nowFrames)
        val trackCount = trackRange.last - trackRange.first + 1
        val trackWidth = size.width / trackCount
        val keylineY = size.height

        val startTick = timeline.tickOfFrame((nowFrames - HIT_FRAMES).coerceAtLeast(0L))
        val lookaheadTicks = ceil(keylineY / tickSizePx).toInt() + 1
        val endTick = (timeline.tickOfFrame(nowFrames) + lookaheadTicks).coerceAtMost(timeline.lengthTicks - 1)
        val fadeLineY = keylineY * 3f / 5f
        val imageSize = noteSizePx.toInt()
        for (tick in startTick..endTick) {
            val events = timeline.eventsByTick.getOrNull(tick) ?: continue
            for (event in events) {
                val distance = tickFloat(timeline, event.frame) - nowTick
                val x = (event.key + event.semitoneOffset - trackRange.first + 0.5f) * trackWidth
                if (distance >= 0f) {
                    // 下落中
                    val y = keylineY - distance * tickSizePx
                    if (y + noteSizePx <= 0f) continue
                    val alpha = if (y >= fadeLineY) basicAlpha else basicAlpha * (y / fadeLineY).coerceIn(0f, 1f)
                    drawNote(
                        noteImage = noteImage,
                        filter = tintFilter(event.instrument, tintCache),
                        center = Offset(x, y - noteSizePx / 2f),
                        sizePx = imageSize,
                        degrees = 0f,
                        scale = 1f,
                        alpha = alpha
                    )
                } else {
                    // 命中绽放
                    val age = nowFrames - event.frame
                    if (age !in 0 until HIT_FRAMES) continue
                    val progress = age.toFloat() / HIT_FRAMES
                    val seed = ((event.frame * 31L + event.key * 100_003L + event.instrument) * 2654435761L).toInt()
                    val spin = (if (seed < 0) -1f else 1f) * (27f + 18f * ((seed ushr 8) and 0xFF) / 255f)
                    val peakScale = 1.7f + 0.2f * ((seed ushr 16) and 0xFF) / 255f

                    drawNote(
                        noteImage = noteImage,
                        filter = tintFilter(event.instrument, tintCache),
                        center = Offset(x, keylineY - noteSizePx / 2f),
                        sizePx = imageSize,
                        degrees = spin * progress,
                        scale = 1f + (peakScale - 1f) * progress,
                        alpha = basicAlpha - progress
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawNote(
    noteImage: ImageBitmap,
    filter: ColorFilter,
    center: Offset,
    sizePx: Int,
    degrees: Float,
    scale: Float,
    alpha: Float
) {
    if (alpha <= 0f) return
    rotate(degrees = degrees, pivot = center) {
        scale(scale = scale, pivot = center) {
            translate(center.x - sizePx / 2f, center.y - sizePx / 2f) {
                drawImage(
                    image = noteImage,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(noteImage.width, noteImage.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(sizePx, sizePx),
                    alpha = alpha,
                    filterQuality = FilterQuality.None,
                    colorFilter = filter
                )
            }
        }
    }
}

/** 音色槽位的音符上色滤镜，按音色缓存 */
private fun tintFilter(instrument: Int, cache: HashMap<Int, ColorFilter>): ColorFilter =
    cache.getOrPut(instrument) {
        val rgb = if (instrument in VANILLA_INSTRUMENT_COLORS.indices) {
            VANILLA_INSTRUMENT_COLORS[instrument]
        } else {
            CUSTOM_INSTRUMENT_COLORS[((instrument - VANILLA_INSTRUMENT_COLORS.size).mod(CUSTOM_INSTRUMENT_COLORS.size))]
        }
        val brighten = 1.5f // 提亮配色
        val color = Color(
            red = ((rgb shr 16) and 0xFF) * brighten / 255f,
            green = ((rgb shr 8) and 0xFF) * brighten / 255f,
            blue = (rgb and 0xFF) * brighten / 255f,
            alpha = 1f
        )

        ColorFilter.colorMatrix(
            ColorMatrix().apply {
                setToScale(
                    redScale = color.red,
                    greenScale = color.green,
                    blueScale = color.blue,
                    alphaScale = 1f
                )
            }
        )
    }


/** 轨道音域：实际音高（含自定义乐器基准偏移）两端对齐八度，不足两个八度（25 半音）时居中扩展 */
internal fun fallTrackRange(timeline: SongTimeline): IntRange {
    var lowest = Int.MAX_VALUE
    var highest = Int.MIN_VALUE
    for (bucket in timeline.eventsByTick) {
        if (bucket == null) continue
        for (event in bucket) {
            val sounded = event.key + event.semitoneOffset
            if (sounded < lowest) lowest = sounded
            if (sounded > highest) highest = sounded
        }
    }
    if (lowest > highest) return 0..23
    val low = lowest - floorMod12(lowest)
    val high = highest + 11 - floorMod12(highest)
    val pad = 25 - (high - low + 1)
    return if (pad > 0) (low - pad / 2)..(high + pad - pad / 2) else low..high
}

/** 帧所在的连续 tick 位置（整数 tick 加帧内插小数），变速谱面由 tick 帧表精确换算 */
internal fun tickFloat(timeline: SongTimeline, frame: Long): Float {
    val tick = timeline.tickOfFrame(frame)
    val start = timeline.tickFrames[tick]
    val span = (timeline.tickFrames[tick + 1] - start).coerceAtLeast(1L)
    return tick + ((frame - start).toFloat() / span).coerceIn(0f, 1f)
}


private class FallClock {
    private var anchorFrames = 0L
    private var anchorNanos = 0L
    private var lastFrames = -1L
    private var lastTick = -1

    fun sync(state: NbsPlaybackState, timeline: SongTimeline, frameNanos: Long): Long {
        if (state.playedFrames != lastFrames || state.currentTick != lastTick) {
            val interpolated = nowFrames(frameNanos)
            val jumped = abs(state.currentTick - timeline.tickOfFrame(interpolated.coerceIn(0L, timeline.endFrame))) > 4
            anchorFrames = if (jumped) timeline.frameOfTick(state.currentTick) else state.playedFrames
            anchorNanos = frameNanos
            lastFrames = state.playedFrames
            lastTick = state.currentTick
        }
        val frames = if (state.playState == NbsPlayState.PLAYING) nowFrames(frameNanos) else anchorFrames
        return frames.coerceIn(0L, timeline.endFrame)
    }

    private fun nowFrames(frameNanos: Long): Long =
        anchorFrames + (frameNanos - anchorNanos) * SongTimeline.OUTPUT_RATE / 1_000_000_000L
}