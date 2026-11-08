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
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.sqrt

/** 真实谱面 + 母线效果整曲渲染：调度不受影响、尾音可闻；渲染结果写 WAV 供人工 A/B 试听 */
class NbsEffectsCorpusRenderTest {

    private val corpusDir = """D:\APP\Minecraft-Note-Block-Studio\Songs"""
    private val outDir = File("build/nbs-effects-test")

    /** 试听用开启效果配置：滤波 + 回声 + 混响 */
    private val wetConfig = MasterEffectsConfig(
        filter = FilterConfig(enabled = true, lowpassHz = 12_000f),
        echo = EchoConfig(enabled = true, delayMs = 220f, feedback = 0.3f, wet = 0.25f),
        reverb = ReverbConfig(enabled = true, roomSize = 0.6f, damping = 0.4f, wet = 0.35f),
    )

    @Test
    fun `entire corpus renders with effects enabled`() {
        val dir = File(corpusDir)
        assumeTrue("corpus dir not present", dir.isDirectory)
        val files = dir.listFiles { f -> f.name.endsWith(".nbs", ignoreCase = true) }!!.sortedBy { it.name }
        for (file in files) {
            val song = NbsParser.parse(file)
            val rendered = render(file, wetConfig)
            if (song.loop && song.maxLoopCount == 0) {
                assertTrue("${file.name}: 状态异常 ${rendered.state}", rendered.finished)
            } else {
                assertEquals("${file.name}: 未自然播完", MixState.FINISHED, rendered.state)
            }
            if (rendered.totalEvents > 0) {
                assertTrue("${file.name}: 渲染无声 rms=${rendered.rms()}", rendered.rms() > 0.001)
            }
        }
    }

    @Test
    fun `reverb tail exceeds dry tail and dumps wav for listening`() {
        val dir = File(corpusDir)
        assumeTrue("corpus dir not present", dir.isDirectory)
        // 只测无循环谱面：循环会把循环段音符按墙钟时间重放进尾窗，破坏"尾窗只有效果链"的前提
        val files = dir.listFiles { f -> f.name.endsWith(".nbs", ignoreCase = true) }!!.sortedBy { it.name }
        val found = files.firstNotNullOfOrNull { candidate ->
            runCatching { NbsParser.parse(candidate) }.getOrNull()
                ?.takeIf { !it.loop }
                ?.let { candidate }
        }
        assumeTrue("无非循环谱面可测", found != null)
        val file = found!!

        // 0.1s 短样本：干声余音 0.1s 内结束，最后一个音符之后的窗口只反映效果链输出
        val dry = render(file, MasterEffectsConfig(), sampleFrames = 4_800, collectPcm = true)
        val wet = render(file, wetConfig, sampleFrames = 4_800, collectPcm = true)
        assertTrue("效果尾音不应短于干声", wet.pcm.size >= dry.pcm.size)

        // 尾窗取最后一个音符之后 0.2s~0.7s，避开干声余音与文件末尾的空白段
        val tailStart = dry.lastEventFrame + 9_600
        val dryTail = dry.rms(tailStart, tailStart + 24_000)
        val wetTail = wet.rms(tailStart, tailStart + 24_000)
        println("${file.name}: lastEventFrame=${dry.lastEventFrame} dryTail=$dryTail wetTail=$wetTail")
        assertTrue("湿声尾音应明显可闻 wetTail=$wetTail", wetTail > 0.005)
        assertTrue("湿声尾音应远高于干声 dryTail=$dryTail wetTail=$wetTail", wetTail > dryTail * 5)

        val baseName = file.nameWithoutExtension
        TestWavWriter.write(File(outDir, "$baseName-dry.wav"), dry.pcm, 2, SongTimeline.OUTPUT_RATE)
        TestWavWriter.write(File(outDir, "$baseName-wet.wav"), wet.pcm, 2, SongTimeline.OUTPUT_RATE)
        println("WAV written to ${outDir.absolutePath}")
    }

    private class RenderResult(
        val state: MixState,
        val totalEvents: Int,
        val lastEventFrame: Long,
        /** 全体样本平方和（PCM 未收集时为唯一能量来源） */
        private val sumSquares: Double,
        private val sampleCount: Int,
        val pcm: ShortArray,
    ) {
        val finished: Boolean get() = state == MixState.PLAYING || state == MixState.RING_OUT

        fun rms(): Double {
            if (sampleCount == 0) return 0.0
            return sqrt(sumSquares / sampleCount) / 32768.0
        }

        /** [fromFrame] 到 [toFrame] 的 RMS；toFrame 超出渲染长度时取到末尾 */
        fun rms(fromFrame: Long, toFrame: Long): Double {
            if (pcm.isEmpty()) return rms()
            val startIdx = (fromFrame * 2).coerceIn(0L, pcm.size.toLong()).toInt()
            val endIdx = (toFrame * 2).coerceIn(startIdx.toLong(), pcm.size.toLong()).toInt()
            if (endIdx <= startIdx) return 0.0
            var sum = 0.0
            for (i in startIdx until endIdx) {
                val v = pcm[i] / 32768.0
                sum += v * v
            }
            return sqrt(sum / (endIdx - startIdx))
        }
    }

    /** 整曲渲染；[collectPcm] 为 true 时保留 PCM（仅用于单曲导出，整曲库收集会撑爆内存） */
    private fun render(
        file: File,
        effects: MasterEffectsConfig,
        sampleFrames: Int = 48_000,
        collectPcm: Boolean = false
    ): RenderResult {
        val song = NbsParser.parse(file)
        val sample = DecodedSample(FloatArray(sampleFrames) { 0.8f }, SongTimeline.OUTPUT_RATE)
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
        val totalEvents = timeline.eventsByTick.sumOf { it?.size ?: 0 }
        var lastEventFrame = 0L
        timeline.eventsByTick.forEach { events ->
            events?.forEach { if (it.frame > lastEventFrame) lastEventFrame = it.frame }
        }

        val core = NbsMixerCore({}, NbsMixerCore.DEFAULT_MAX_VOICES)
        core.handleCommand(LoadCommand(timeline, samples, autoPlay = true))
        core.handleCommand(SetEffectsCommand(effects))

        val out = ShortArray(SongTimeline.BLOCK_FRAMES * 2)
        val blocks = if (collectPcm) ArrayList<ShortArray>() else null
        var sumSquares = 0.0
        var sampleCount = 0
        // 无限循环谱面只渲染两圈规模；其余渲染到自然结束
        val blockBudget = if (song.loop && song.maxLoopCount == 0) {
            (timeline.endFrame * 2 / SongTimeline.BLOCK_FRAMES).toInt() + 4
        } else Int.MAX_VALUE
        var count = 0
        while (core.mixState != MixState.FINISHED && count < blockBudget) {
            core.renderBlock(out)
            for (v in out) sumSquares += v.toDouble() * v
            sampleCount += out.size
            blocks?.add(out.copyOf())
            count++
        }
        val pcm = if (blocks != null) {
            ShortArray(blocks.size * SongTimeline.BLOCK_FRAMES * 2).also { pcm ->
                blocks.forEachIndexed { index, block ->
                    System.arraycopy(block, 0, pcm, index * block.size, block.size)
                }
            }
        } else ShortArray(0)
        return RenderResult(core.mixState, totalEvents, lastEventFrame, sumSquares, sampleCount, pcm)
    }
}
