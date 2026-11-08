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

import com.movtery.zalithlauncher.note_weaver.audio.effects.EchoConfig
import com.movtery.zalithlauncher.note_weaver.audio.effects.FilterConfig
import com.movtery.zalithlauncher.note_weaver.audio.effects.MasterEffectsConfig
import com.movtery.zalithlauncher.note_weaver.audio.effects.ReverbConfig
import com.movtery.zalithlauncher.note_weaver.format.NbsInstrument
import com.movtery.zalithlauncher.note_weaver.format.NbsParser
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** 母线效果开销基准：同一谱面效果开/关的块均耗时对比，块均接近 50ms 即有断流风险 */
class NbsEffectsBenchmarkTest {

    private val corpusDir = """D:\APP\Minecraft-Note-Block-Studio\Songs"""

    private val wetConfig = MasterEffectsConfig(
        filter = FilterConfig(enabled = true, lowpassHz = 12_000f),
        echo = EchoConfig(enabled = true, delayMs = 220f, feedback = 0.3f, wet = 0.25f),
        reverb = ReverbConfig(enabled = true, roomSize = 0.6f, damping = 0.4f, wet = 0.35f),
    )

    @Test
    fun `benchmark effects on vs off`() {
        val dir = File(corpusDir)
        assumeTrue("corpus dir not present", dir.isDirectory)
        val files = dir.listFiles { f -> f.name.endsWith(".nbs", ignoreCase = true) }!!.sortedBy { it.name }

        val sample = DecodedSample(FloatArray(48_000) { 0.8f }, 48_000)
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
            val dry = measure(timeline, samples, MasterEffectsConfig())
            val wet = measure(timeline, samples, wetConfig)
            println(
                "${file.name}: dry avg=${"%.3f".format(dry.first)}ms p99=${"%.3f".format(dry.second)}ms | " +
                    "wet avg=${"%.3f".format(wet.first)}ms p99=${"%.3f".format(wet.second)}ms"
            )
        }
    }

    /** 整曲渲染并统计每块耗时，返回 avg 与 p99（毫秒） */
    private fun measure(
        timeline: SongTimeline,
        samples: Map<Int, DecodedSample?>,
        effects: MasterEffectsConfig
    ): Pair<Double, Double> {
        val out = ShortArray(SongTimeline.BLOCK_FRAMES * 2)
        val warmup = NbsMixerCore({}, NbsMixerCore.DEFAULT_MAX_VOICES)
        warmup.handleCommand(LoadCommand(timeline, samples, autoPlay = true))
        warmup.handleCommand(SetEffectsCommand(effects))
        repeat(20) {
            if (warmup.mixState == MixState.FINISHED) return@repeat
            warmup.renderBlock(out)
        }

        val core = NbsMixerCore({}, NbsMixerCore.DEFAULT_MAX_VOICES)
        core.handleCommand(LoadCommand(timeline, samples, autoPlay = true))
        core.handleCommand(SetEffectsCommand(effects))
        val times = ArrayList<Long>(4096)
        val blockBudget = if (timeline.loopEnabled && timeline.maxLoopCount == 0) {
            (timeline.endFrame * 2 / SongTimeline.BLOCK_FRAMES).toInt() + 4
        } else Int.MAX_VALUE
        var blocks = 0
        while (core.mixState != MixState.FINISHED && blocks < blockBudget) {
            val start = System.nanoTime()
            core.renderBlock(out)
            times.add(System.nanoTime() - start)
            blocks++
        }
        times.sort()
        val avg = times.average() / 1e6
        val p99 = times[(times.size * 99 / 100).coerceAtMost(times.size - 1)] / 1e6
        return avg to p99
    }
}
