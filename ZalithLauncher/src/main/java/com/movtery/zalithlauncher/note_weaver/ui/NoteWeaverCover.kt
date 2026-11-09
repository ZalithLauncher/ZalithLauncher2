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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.note_weaver.audio.NbsNotePlaybackEvent
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

private const val PARTICLE_DURATION_MS = 800

private class NoteParticle(
    val slot: Int,
    val layerCount: Int,
    val drift: Float,
    val distance: Float,
    val rotation: Float
) {
    val progress = Animatable(0f)
}

@Composable
fun NoteWeaverCover(
    noteEvent: NbsNotePlaybackEvent,
    modifier: Modifier = Modifier
) {
    val resources = LocalResources.current
    val coverBitmap = remember(resources) { decodePixelArt(resources, R.drawable.img_note_block) }
    val noteBitmap = remember(resources) { decodePixelArt(resources, R.drawable.img_note) }

    // 槽位色相均分
    val tintFilters = remember { mutableMapOf<Int, Array<ColorFilter>>() }
    fun filterFor(layerCount: Int, slot: Int): ColorFilter =
        tintFilters.getOrPut(layerCount) {
            Array(layerCount) { slotInSong ->
                val hue = slotInSong * 360f / layerCount
                val color = Color.hsv(hue, 0.65f, 0.95f)
                // 白模上色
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
        }[slot.coerceIn(0, layerCount - 1)]

    // 每个音符事件都会生成新粒子
    val particles = remember { mutableStateListOf<NoteParticle>() }
    val animationScope = rememberCoroutineScope()
    LaunchedEffect(noteEvent.sequence) {
        noteEvent.layerSlots.forEach { slot ->
            if (slot !in 0..<noteEvent.layerCount) return@forEach
            val particle = NoteParticle(
                slot = slot,
                layerCount = noteEvent.layerCount,
                drift = Random.nextFloat() * 2f - 1f,
                distance = 0.65f + Random.nextFloat() * 0.35f,
                rotation = (Random.nextFloat() - 0.5f) * 100f
            )
            particles.add(particle)
            animationScope.launch {
                particle.progress.animateTo(1f, tween(PARTICLE_DURATION_MS))
                particles.remove(particle)
            }
        }
    }

    Canvas(modifier = modifier) {
        // 音符盒封面
        val coverScale = max(size.width / coverBitmap.width, size.height / coverBitmap.height)
        val coverWidth = coverBitmap.width * coverScale
        val coverHeight = coverBitmap.height * coverScale
        translate((size.width - coverWidth) / 2f, (size.height - coverHeight) / 2f) {
            scale(coverScale, coverScale, pivot = Offset.Zero) {
                drawImage(
                    image = coverBitmap,
                    filterQuality = FilterQuality.None
                )
            }
        }

        // 音符粒子动效
        val particleSize = 22.dp.toPx()
        val particleSizeInt = particleSize.roundToInt()
        particles.forEach { particle ->
            val fraction = particle.progress.value
            if (fraction >= 1f) return@forEach
            val slotCenter = size.width * (particle.slot + 0.5f) / particle.layerCount
            val x = slotCenter - particleSize / 2f + particle.drift * 42f * fraction
            val y = size.height - particleSize - size.height * particle.distance * fraction
            rotate(
                degrees = particle.rotation * fraction,
                pivot = Offset(x + particleSize / 2f, y + particleSize / 2f)
            ) {
                translate(x, y) {
                    drawImage(
                        image = noteBitmap,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(noteBitmap.width, noteBitmap.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(particleSizeInt, particleSizeInt),
                        alpha = 1f - fraction,
                        filterQuality = FilterQuality.None,
                        colorFilter = filterFor(particle.layerCount, particle.slot)
                    )
                }
            }
        }
    }
}

private fun decodePixelArt(resources: Resources, id: Int): ImageBitmap =
    BitmapFactory.decodeResource(
        resources,
        id,
        BitmapFactory.Options().apply { inScaled = false }
    ).asImageBitmap()

