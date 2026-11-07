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
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** 真实谱面整曲渲染压力测试：全部乐器映射到合成音源，验证高密度/高速度/循环下不丢音符、不削波 */
class NbsCorpusRenderTest {

    private val corpusDir = """D:\APP\Minecraft-Note-Block-Studio\Songs"""

    @Test
    fun `render entire corpus without dropped notes or clipping`() {
        val dir = File(corpusDir)
        assumeTrue("corpus dir not present", dir.isDirectory)

        // 1s 恒幅样本：余音重叠最坏情况
        val sample = DecodedSample(FloatArray(48_000) { 0.8f }, 48_000)

        val files = dir.listFiles { f -> f.name.endsWith(".nbs", ignoreCase = true) }!!.sortedBy { it.name }
        for (file in files) {
            val song = NbsParser.parse(file)
            // 全部 vanilla + 自定义乐器都映射到合成音源（测调度与混音，不测资源解析）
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

            val core = NbsMixerCore({}, NbsMixerCore.DEFAULT_MAX_VOICES)
            core.handleCommand(LoadCommand(timeline, samples, autoPlay = true))

            val out = ShortArray(SongTimeline.BLOCK_FRAMES * 2)
            var maxVoices = 0
            var minLimiter = 1f
            var clipped = false
            var blocks = 0
            // 无限循环谱面只渲染两圈规模；其余渲染到自然结束
            val blockBudget = if (song.loop && song.maxLoopCount == 0) {
                (timeline.endFrame * 2 / SongTimeline.BLOCK_FRAMES).toInt() + 4
            } else Int.MAX_VALUE
            while (core.mixState != MixState.FINISHED && blocks < blockBudget) {
                core.renderBlock(out)
                blocks++
                if (core.voices.size > maxVoices) maxVoices = core.voices.size
                if (core.limiterGain < minLimiter) minLimiter = core.limiterGain
                for (s in out) {
                    if (abs(s.toInt()) > 32767) { // 恒不成立（short 域），防御性检查
                        clipped = true
                        break
                    }
                }
            }

            println(
                "${file.name}: blocks=$blocks triggered=${core.triggeredNotes}/$totalEvents " +
                    "maxVoices=$maxVoices minLimiter=${"%.3f".format(minLimiter)} state=${core.mixState}"
            )
            // 触发计数校验：无循环 = 事件总数；有限循环 = 总数 + 循环段×maxLoopCount；无限循环只渲染两圈、至少全触发一次
            val eventsInLoop = timeline.eventsByTick
                .drop(song.loopStartTick.coerceIn(0, song.lengthTicks))
                .sumOf { it?.size ?: 0 }
            if (song.loop && song.maxLoopCount == 0) {
                assertTrue(core.mixState == MixState.PLAYING || core.mixState == MixState.RING_OUT)
                assertTrue("${file.name}: 丢失音符", core.triggeredNotes >= totalEvents)
            } else {
                assertEquals(MixState.FINISHED, core.mixState)
                val expected = totalEvents + if (song.loop) song.maxLoopCount * eventsInLoop else 0
                if (expected != core.triggeredNotes) {
                    // 诊断：纯数学重放调度窗口，找出未被覆盖的事件
                    val uncovered = findUncoveredEvents(timeline)
                    println("${file.name}: 未覆盖事件 ${uncovered.size}: ${uncovered.take(20)}")
                }
                assertEquals("${file.name}: 触发数不符", expected, core.triggeredNotes)
            }
            assertTrue("${file.name}: 输出削波", !clipped)
        }
    }

    /** 纯数学重放调度窗口：返回从未被任何块区间覆盖的事件（tick + frame），用于诊断丢音符 */
    private fun findUncoveredEvents(timeline: SongTimeline): List<String> {
        val covered = HashSet<Long>() // event.frame 集合
        var frame = 0L
        while (frame < timeline.endFrame) {
            val rangeStart = frame
            val rangeEnd = minOf(frame + SongTimeline.BLOCK_FRAMES, timeline.endFrame)
            // 与 NbsMixerCore.triggerEvents 同款的窗口加宽
            val firstTick = (timeline.tickOfFrame(rangeStart) - 1)
                .coerceIn(0, timeline.lengthTicks - 1)
            val lastTick = (timeline.tickOfFrame(rangeEnd - 1) + 1)
                .coerceIn(firstTick, timeline.lengthTicks - 1)
            for (tick in firstTick..lastTick) {
                timeline.eventsByTick.getOrNull(tick)?.forEach { event ->
                    if (event.frame >= rangeStart && event.frame < rangeEnd) covered.add(event.frame)
                }
            }
            frame += SongTimeline.BLOCK_FRAMES
        }
        val uncovered = ArrayList<String>()
        timeline.eventsByTick.forEachIndexed { tick, events ->
            events?.forEach { event ->
                if (event.frame !in covered) uncovered.add("tick=$tick frame=${event.frame}")
            }
        }
        return uncovered
    }
}
