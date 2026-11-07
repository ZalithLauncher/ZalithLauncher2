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

import com.movtery.zalithlauncher.note_weaver.audio.buildTickTempos
import com.movtery.zalithlauncher.note_weaver.format.NbsCustomInstrument
import com.movtery.zalithlauncher.note_weaver.format.NbsLayer
import com.movtery.zalithlauncher.note_weaver.format.NbsNote
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import junit.framework.TestCase.assertEquals
import org.junit.Test

class NbsTimeTest {

    @Test
    fun `formats tick using NBS time string layout`() {
        val song = song(tempo = 10f, lengthTicks = 40_000)

        assertEquals("00:00:00;000", formatNbsTickTime(song, buildTickTempos(song), 0))
        assertEquals("00:00:12;300", formatNbsTickTime(song, buildTickTempos(song), 123))
        assertEquals("01:01:01;200", formatNbsTickTime(song, buildTickTempos(song), 36_612))
    }

    @Test
    fun `tempo changer uses tempo active at requested tick rather than physical duration`() {
        val song = song(
            tempo = 10f,
            lengthTicks = 5,
            layers = mapOf(
                0 to NbsLayer(0, "", 100, 100, mapOf(2 to NbsNote(16, 45, 100, 100, 300)))
            ),
            customInstruments = listOf(NbsCustomInstrument(0, "Tempo Changer", "", 45, 1))
        )
        val tickTempos = buildTickTempos(song)

        assertEquals("00:00:00;100", formatNbsTickTime(song, tickTempos, 1))
        assertEquals("00:00:00;200", formatNbsTickTime(song, tickTempos, 4))
        assertEquals("00:00:00;250", formatNbsTickTime(song, tickTempos, 5))
    }

    @Test
    fun `tick is clamped to song bounds and milliseconds are floored`() {
        val song = song(tempo = 43.46f, lengthTicks = 2)
        val tickTempos = buildTickTempos(song)

        assertEquals(formatNbsTickTime(song, tickTempos, 0), formatNbsTickTime(song, tickTempos, -1))
        assertEquals(formatNbsTickTime(song, tickTempos, 2), formatNbsTickTime(song, tickTempos, 3))
        assertEquals("00:00:00;023", formatNbsTickTime(song, tickTempos, 1))
        assertEquals("00:00:59;999", formatNbsTime(59.9999))
    }

    private fun song(
        tempo: Float,
        lengthTicks: Int,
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
}
