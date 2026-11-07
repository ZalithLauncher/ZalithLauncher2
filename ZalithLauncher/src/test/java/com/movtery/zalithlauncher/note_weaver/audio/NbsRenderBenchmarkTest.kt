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

import com.movtery.zalithlauncher.note_weaver.format.NbsInstrument
import com.movtery.zalithlauncher.note_weaver.format.NbsParser
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * 混音性能基准：整曲渲染并输出每块（50ms）耗时分布、并发峰值与余量。
 * 块均耗时接近块时长即意味着设备端断流。
 */
class NbsRenderBenchmarkTest {

    private val corpusDir = """D:\APP\Minecraft-Note-Block-Studio\Songs"""

    @Test
    fun `benchmark render block times`() {
        val dir = File(corpusDir)
        assumeTrue("corpus dir not present", dir.isDirectory)

        val sample = DecodedSample(FloatArray(48_000) { 0.8f }, 48_000)
        val files = dir.listFiles { f -> f.name.endsWith(".nbs", ignoreCase = true) }!!.sortedBy { it.name }

        for (file in files) {
            val song = NbsParser.parse(file)
            val samples = HashMap<Int, DecodedSample?>()
            song.usedInstruments.forEach { samples[it.id] = sample }
            song.customInstruments.forEach { samples[NbsInstrument.VANILLA_COUNT + it.index] = sample }
            val timeline = buildTimeline(
                song,
                sounds = song.customInstruments.associate {
                    val slot = NbsInstrument.VANILLA_COUNT + it.index
                    slot to InstrumentSound(slot, "fake", "fake", file)
                }
            )
            val core = NbsMixerCore({}, NbsMixerCore.DEFAULT_MAX_VOICES)
            core.handleCommand(LoadCommand(timeline, samples, autoPlay = true))

            val out = ShortArray(SongTimeline.BLOCK_FRAMES * 2)
            val times = ArrayList<Long>(4096)
            var maxVoices = 0
            var maxVoicesBlock = 0
            var minBudget = Int.MAX_VALUE
            var blocks = 0
            val blockBudget = if (song.loop && song.maxLoopCount == 0) {
                (timeline.endFrame / SongTimeline.BLOCK_FRAMES).toInt() + 4
            } else Int.MAX_VALUE
            val totalStart = System.nanoTime()
            while (core.mixState != MixState.FINISHED && blocks < blockBudget) {
                val t0 = System.nanoTime()
                core.renderBlock(out)
                val cost = System.nanoTime() - t0
                times.add(cost)
                if (core.voices.size > maxVoices) {
                    maxVoices = core.voices.size
                    maxVoicesBlock = blocks
                }
                if (core.voiceBudget < minBudget) minBudget = core.voiceBudget
                blocks++
            }
            val totalMs = (System.nanoTime() - totalStart) / 1_000_000.0

            times.sort()
            val avg = times.average() / 1e6
            val p99 = times[(times.size * 99 / 100).coerceAtMost(times.size - 1)] / 1e6
            val max = times.last() / 1e6
            println(
                "${file.name}: blocks=$blocks wall=${"%.0f".format(totalMs)}ms " +
                    "avg=${"%.3f".format(avg)}ms p99=${"%.3f".format(p99)}ms max=${"%.3f".format(max)}ms " +
                    "headroom=${"%.0f".format((50 - avg) / 50 * 100)}% " +
                    "maxVoices=$maxVoices@block$maxVoicesBlock minBudget=$minBudget " +
                    "skipped=${core.skippedEvents} tempo=${song.tempo}"
            )
        }
    }
}
