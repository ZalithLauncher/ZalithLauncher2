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

package com.movtery.zalithlauncher.note_weaver.format

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** 真实谱面语料诊断：解析全部谱面并输出结构统计（自定义乐器、变速、密度等） */
class NbsSongCorpusTest {

    @Test
    fun `dump corpus structure`() {
        val dir = File("""D:\APP\Minecraft-Note-Block-Studio\Songs""")
        assumeTrue("corpus dir not present", dir.isDirectory)

        val files = dir.listFiles { f -> f.name.endsWith(".nbs", ignoreCase = true) }!!.sortedBy { it.name }
        println("=== corpus: ${files.size} songs ===")
        for (file in files) {
            val song = try {
                NbsParser.parse(file)
            } catch (e: NbsFormatException) {
                println("${file.name}: PARSE FAILED: ${e.message}")
                continue
            }
            val noteCount = song.layers.values.sumOf { it.notes.size }
            val maxNoteTick = song.layers.values.flatMap { it.notes.keys }.maxOrNull() ?: -1
            val maxPerTick = song.layers.values
                .flatMap { it.notes.keys }
                .groupingBy { it }.eachCount()
                .maxByOrNull { it.value }?.value ?: 0
            println("  derived lengthTicks=${song.lengthTicks} (maxNoteTick=$maxNoteTick)")
            val tempoChangers = song.customInstruments.filter {
                it.name.equals("Tempo Changer", ignoreCase = true)
            }
            val tempoNotes = if (tempoChangers.isEmpty()) 0 else {
                val ids = tempoChangers.map { it.index + NbsInstrument.VANILLA_COUNT }.toSet()
                song.layers.values.sumOf { layer -> layer.notes.values.count { it.instrument in ids } }
            }
            println(buildString {
                append("${file.name}\n")
                append("  v${song.version} tempo=${song.tempo} ticks=${song.lengthTicks} layers=${song.layers.size} ")
                append("notes=$noteCount maxNotesPerTick=$maxPerTick loop=${song.loop}(${song.maxLoopCount})@${song.loopStartTick}\n")
                append("  vanilla used: ${song.usedInstruments.joinToString { it.soundName }.ifEmpty { "none" }}\n")
                append("  custom declared (${song.customInstruments.size}):")
                song.customInstruments.forEach {
                    append("\n    [${it.index}] name='${it.name}' file='${it.file}' key=${it.key}")
                }
                if (tempoNotes > 0) append("\n  TEMPO CHANGER notes: $tempoNotes")
            })
            // tempo changer 详情：pitch → 新 tempo
            if (tempoNotes > 0) {
                val ids = tempoChangers.map { it.index + NbsInstrument.VANILLA_COUNT }.toSet()
                val changes = song.layers.values.flatMap { layer ->
                    layer.notes.entries.filter { it.value.instrument in ids }
                        .map { (tick, note) -> tick to note.pitchCents / 15f }
                }.sortedBy { it.first }
                println("  tempo map: ${changes.take(20).joinToString { "${it.first}->${"%.2f".format(it.second)}tps" }}${if (changes.size > 20) " ... (${changes.size} changes)" else ""}")
            }
            // 时间线事件统计：逐音符建事件，与原始音符数对比体现被排除的变速器/无声/未解析音符量
            val timeline = com.movtery.zalithlauncher.note_weaver.audio.buildTimeline(
                song,
                sounds = song.customInstruments.indices.associate { index ->
                    val slot = NbsInstrument.VANILLA_COUNT + index
                    slot to com.movtery.zalithlauncher.note_weaver.audio.InstrumentSound(
                        slot, "fake", "fake", java.io.File("fake")
                    )
                }
            )
            val mergedTotal = timeline.eventsByTick.sumOf { it?.size ?: 0 }
            val mergedMax = timeline.eventsByTick.maxByOrNull { it?.size ?: 0 }?.size ?: 0
            println("  timeline events: $mergedTotal (raw notes $noteCount), maxEventsPerTick=$mergedMax (raw $maxPerTick)")
            println()
        }
    }
}
