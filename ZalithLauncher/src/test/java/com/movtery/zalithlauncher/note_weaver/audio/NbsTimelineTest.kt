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

package com.movtery.zalithlauncher.note_weaver.audio

import com.movtery.zalithlauncher.note_weaver.format.NbsCustomInstrument
import com.movtery.zalithlauncher.note_weaver.format.NbsInstrument
import com.movtery.zalithlauncher.note_weaver.format.NbsLayer
import com.movtery.zalithlauncher.note_weaver.format.NbsNote
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class NbsTimelineTest {

    private fun song(
        tempo: Float = 10f,
        lengthTicks: Int = 100,
        loop: Boolean = true,
        maxLoopCount: Int = 0,
        loopStartTick: Int = 16,
        customInstruments: List<NbsCustomInstrument> = listOf(NbsCustomInstrument(0, "sine", "sine.ogg", 45, 1)),
        layers: Map<Int, NbsLayer>
    ) = NbsSong(
        version = 5,
        lengthTicks = lengthTicks,
        layerCount = layers.size,
        title = "t",
        author = "a",
        originalAuthor = "",
        description = "",
        tempo = tempo,
        loop = loop,
        maxLoopCount = maxLoopCount,
        loopStartTick = loopStartTick,
        layers = layers,
        customInstruments = customInstruments
    )

    private fun note(key: Int = 45, velocity: Int = 100, panning: Int = 100) =
        NbsNote(instrument = 0, key = key, velocity = velocity, panning = panning, pitchCents = 0)

    @Test
    fun `frames are computed from tempo`() {
        val timeline = buildTimeline(
            song(layers = mapOf(0 to NbsLayer(0, "", 100, 100, mapOf(2 to note()))))
        )

        assertEquals(4800L, timeline.tickFrames[1]) // 48000 / 10 tps
        assertEquals(9600L, timeline.eventsByTick[2]!!.single().frame) // tick 2
        assertEquals(76800L, timeline.loopStartFrame) // tick 16
        assertEquals(480000L, timeline.endFrame) // tick 100
    }

    @Test
    fun `tempo changer notes reshape the tick grid and stay silent`() {
        // Tempo Changer（pitch 600 → 40tps）在 tick 1 生效：帧位 0, 4800, 6000, 7200, 8400
        val source = song(
            tempo = 10f,
            lengthTicks = 4,
            customInstruments = listOf(NbsCustomInstrument(0, "Tempo Changer", "", 45, 1)),
            layers = mapOf(
                0 to NbsLayer(0, "", 100, 100, mapOf(0 to note(), 2 to note())),
                1 to NbsLayer(1, "", 100, 100, mapOf(1 to NbsNote(16, 45, 100, 100, 600)))
            )
        )

        val timeline = buildTimeline(source)

        assertEquals(listOf(0L, 4800L, 6000L, 7200L, 8400L), timeline.tickFrames.toList())
        assertEquals(8400L, timeline.endFrame)
        // 变速音符不产生事件；普通音符帧位落在变速网格上
        val events = timeline.eventsByTick.flatMap { it?.toList() ?: emptyList() }
        assertEquals(2, events.size)
        assertEquals(0L, events[0].frame) // tick 0（变速前 4800/tick）
        assertEquals(6000L, events[1].frame) // tick 2（变速后 1200/tick）
    }

    @Test
    fun `tempo changer floors pitch divided by fifteen`() {
        val source = song(
            tempo = 10f,
            lengthTicks = 2,
            customInstruments = listOf(NbsCustomInstrument(0, "Tempo Changer", "", 45, 1)),
            layers = mapOf(
                0 to NbsLayer(0, "", 100, 100, mapOf(0 to NbsNote(16, 45, 100, 100, 154)))
            )
        )

        val timeline = buildTimeline(source)

        assertEquals(listOf(0L, 4800L, 9600L), timeline.tickFrames.toList())
    }

    @Test
    fun `last tempo changer in layer order wins regardless of map order`() {
        val source = song(
            tempo = 5f,
            lengthTicks = 1,
            customInstruments = listOf(NbsCustomInstrument(0, "Tempo Changer", "", 45, 1)),
            layers = mapOf(
                1 to NbsLayer(1, "", 100, 100, mapOf(0 to NbsNote(16, 45, 100, 100, 300))),
                0 to NbsLayer(0, "", 100, 100, mapOf(0 to NbsNote(16, 45, 100, 100, 150)))
            )
        )

        val timeline = buildTimeline(source)

        assertEquals(2400L, timeline.endFrame)
    }

    @Test
    fun `center pan yields constant power gains`() {
        val timeline = buildTimeline(
            song(layers = mapOf(0 to NbsLayer(0, "", 100, 100, mapOf(0 to note()))))
        )

        val event = timeline.eventsByTick[0]!!.single()
        assertEquals(sqrt(0.5).toFloat(), event.gainL, 1e-4f)
        assertEquals(sqrt(0.5).toFloat(), event.gainR, 1e-4f)
    }

    @Test
    fun `layer and note pan are averaged per spec`() {
        // 层全右(200) + 音符全左(0) → 均值 100 = 居中
        val averaged = buildTimeline(
            song(layers = mapOf(0 to NbsLayer(0, "", 100, 200, mapOf(0 to note(panning = 0)))))
        ).eventsByTick[0]!!.single()
        assertEquals(sqrt(0.5).toFloat(), averaged.gainL, 1e-4f)
        assertEquals(sqrt(0.5).toFloat(), averaged.gainR, 1e-4f)

        // 层居中(100) → 直接用音符声像：全右(200)
        val right = buildTimeline(
            song(layers = mapOf(1 to NbsLayer(1, "", 100, 100, mapOf(0 to note(panning = 200)))))
        ).eventsByTick[0]!!.single()
        assertEquals(0f, right.gainL, 1e-4f)
        assertEquals(sin(PI / 2).toFloat(), right.gainR, 1e-4f)
        assertEquals(cos(PI / 2).toFloat(), right.gainL, 1e-4f)
    }

    @Test
    fun `layer volume and note velocity scale the gain`() {
        val timeline = buildTimeline(
            song(layers = mapOf(0 to NbsLayer(0, "", 50, 100, mapOf(0 to note(velocity = 40)))))
        )

        val event = timeline.eventsByTick[0]!!.single()
        assertEquals(0.5f * 0.4f * sqrt(0.5).toFloat(), event.gainL, 1e-4f)
    }

    @Test
    fun `silent notes produce no events`() {
        // 像素画封面类谱面会留下大量力度为 0 的无声音符：不建事件、不占混音开销
        val source = song(
            lengthTicks = 2,
            layers = mapOf(
                0 to NbsLayer(0, "", 100, 100, mapOf(0 to note(velocity = 0), 1 to note())),
                1 to NbsLayer(1, "", 0, 100, mapOf(0 to note()))
            )
        )

        val timeline = buildTimeline(source)

        assertNull(timeline.eventsByTick[0]) // 力度为 0 的音符与零音量层都不产生事件
        assertEquals(1, timeline.eventsByTick[1]!!.size)
    }

    @Test
    fun `custom instrument notes are excluded without resolved sounds`() {
        val source = song(
            layers = mapOf(
                0 to NbsLayer(0, "", 100, 100, mapOf(0 to note(), 1 to note(key = 33))),
                1 to NbsLayer(1, "", 100, 100, mapOf(0 to NbsNote(16, 45, 100, 100, 0)))
            )
        )
        val timeline = buildTimeline(source)

        val tick0 = timeline.eventsByTick[0]!!
        assertEquals(1, tick0.size) // 自定义乐器音源未解析时不产生事件
        assertEquals(1, timeline.eventsByTick[1]!!.size)
        assertEquals(setOf(NbsInstrument.HARP), source.usedInstruments)
        assertEquals(setOf(0), source.usedCustomInstrumentIndices)
    }

    @Test
    fun `resolved custom instruments produce events with key offset`() {
        val source = song(
            customInstruments = listOf(NbsCustomInstrument(0, "sine", "sine.ogg", 50, 1)),
            layers = mapOf(
                0 to NbsLayer(0, "", 100, 100, mapOf(0 to NbsNote(16, 45, 100, 100, 0)))
            )
        )
        // 自定义乐器[0] 声明基准键位 50：音符 key 45 → 偏移 5 个半音
        val timeline = buildTimeline(
            source,
            sounds = mapOf(16 to InstrumentSound(16, "minecraft/sounds/note/bell.ogg", "36", java.io.File("x")))
        )

        val event = timeline.eventsByTick[0]!!.single()
        assertEquals(16, event.instrument)
        assertEquals(5, event.semitoneOffset)
        assertEquals(0L, event.frame) // 音符在 tick 0
    }

    @Test
    fun `infinite and counted loop configurations are preserved`() {
        val infinite = buildTimeline(song(maxLoopCount = 0, layers = emptyMap()))
        assertTrue(infinite.loopEnabled)
        assertEquals(0, infinite.maxLoopCount)

        val counted = buildTimeline(song(maxLoopCount = 3, loopStartTick = 5, layers = emptyMap()))
        assertEquals(3, counted.maxLoopCount)
        assertEquals(5 * 4800L, counted.loopStartFrame)

        val noLoop = buildTimeline(song(loop = false, layers = emptyMap()))
        assertEquals(false, noLoop.loopEnabled)
    }
}
