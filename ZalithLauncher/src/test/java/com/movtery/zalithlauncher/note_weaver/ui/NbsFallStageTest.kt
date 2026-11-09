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

import com.movtery.zalithlauncher.note_weaver.audio.InstrumentSound
import com.movtery.zalithlauncher.note_weaver.audio.buildTimeline
import com.movtery.zalithlauncher.note_weaver.format.NbsCustomInstrument
import com.movtery.zalithlauncher.note_weaver.format.NbsLayer
import com.movtery.zalithlauncher.note_weaver.format.NbsNote
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import junit.framework.TestCase.assertEquals
import org.junit.Test
import java.io.File

/** 下落舞台的纯函数测试：轨道音域计算与帧→tick 换算 */
class NbsFallStageTest {

    private fun song(
        tempo: Float = 10f,
        lengthTicks: Int = 100,
        layers: Map<Int, NbsLayer> = emptyMap(),
        customInstruments: List<NbsCustomInstrument> = emptyList()
    ) = NbsSong(
        version = 5,
        lengthTicks = lengthTicks,
        layerCount = layers.size,
        title = "t",
        author = "a",
        originalAuthor = "",
        description = "",
        tempo = tempo,
        loop = false,
        maxLoopCount = 0,
        loopStartTick = 0,
        layers = layers,
        customInstruments = customInstruments
    )

    private fun note(instrument: Int = 0, key: Int = 45) =
        NbsNote(instrument = instrument, key = key, velocity = 100, panning = 100, pitchCents = 0)

    @Test
    fun `track range aligns octaves and pads to two octaves`() {
        // 实际音高 40..50 → 八度对齐 36..59（24 半音），不足两个八度居中扩展为 36..60
        val timeline = buildTimeline(
            song(layers = mapOf(0 to NbsLayer(0, "", 100, 100, mapOf(0 to note(key = 40), 10 to note(key = 50)))))
        )

        assertEquals(36..60, fallTrackRange(timeline))
    }

    @Test
    fun `track range applies custom instrument base offset`() {
        // 自定义乐器基准 key 48 → 偏移 +3：谱面 key 45/57 的实际音高为 48/60 → 轨道 48..72
        val timeline = buildTimeline(
            song(
                layers = mapOf(
                    0 to NbsLayer(
                        0, "", 100, 100,
                        mapOf(0 to note(instrument = 16, key = 45), 10 to note(instrument = 16, key = 57))
                    )
                ),
                customInstruments = listOf(NbsCustomInstrument(0, "Ins", "ins.ogg", 48, 1))
            ),
            sounds = mapOf(16 to InstrumentSound(16, "key", "tag", File("ins.ogg")))
        )

        assertEquals(48..72, fallTrackRange(timeline))
    }

    @Test
    fun `empty timeline falls back to two octaves`() {
        val timeline = buildTimeline(song(layers = emptyMap()))

        assertEquals(0..23, fallTrackRange(timeline))
    }

    @Test
    fun `tick float interpolates inside a tick and clamps at bounds`() {
        val timeline = buildTimeline(
            song(lengthTicks = 100, layers = mapOf(0 to NbsLayer(0, "", 100, 100, mapOf(0 to note()))))
        )

        // tempo 10：4800 帧/tick；tick 内中点 2400 → 0.5
        assertEquals(0.5f, tickFloat(timeline, 2_400))
        assertEquals(50.5f, tickFloat(timeline, 50 * 4_800L + 2_400))
        // 越界钳制：起点 0.0、终点 lengthTicks
        assertEquals(0f, tickFloat(timeline, -100))
        assertEquals(100f, tickFloat(timeline, timeline.endFrame + 5_000))
    }

    @Test
    fun `tick float follows tempo changes via frame table`() {
        // tick 2 起变速到 20tps（2400 帧/tick）：帧表逐段换算
        val timeline = buildTimeline(
            song(
                lengthTicks = 100,
                layers = mapOf(
                    0 to NbsLayer(0, "", 100, 100, mapOf(2 to NbsNote(16, 45, 100, 100, 300)))
                ),
                customInstruments = listOf(NbsCustomInstrument(0, "Tempo Changer", "", 45, 1))
            )
        )

        // tick 1 结束帧 9600，变速后 tick 中点 9600 + 1200 → 2.5
        assertEquals(2.5f, tickFloat(timeline, 10_800))
    }
}
