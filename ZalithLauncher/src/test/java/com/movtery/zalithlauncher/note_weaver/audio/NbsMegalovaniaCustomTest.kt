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

/** Megalovania 自定义乐器链路诊断：解析 → 真实索引音源解析 → 时间线事件 → 渲染验证 */
class NbsMegalovaniaCustomTest {

    private val gameHome = """D:\Game\Minecraft\.minecraft"""
    private val songFile = """D:\APP\Minecraft-Note-Block-Studio\Songs\Megalovania - Super Smash Bros. Ultimate.nbs"""

    @Test
    fun `custom instruments chain works with newest index only`() {
        assumeTrue(File(gameHome, "assets/indexes").isDirectory && File(songFile).isFile)

        val song = NbsParser.parse(File(songFile))
        // 每个自定义乐器的音符用量
        for (custom in song.customInstruments) {
            val id = NbsInstrument.VANILLA_COUNT + custom.index
            val usage = song.layers.values.sumOf { l -> l.notes.values.count { it.instrument == id } }
            val keys = song.layers.values.flatMap { l -> l.notes.values.filter { it.instrument == id }.map { it.key } }
            println("custom[${custom.index}] '${custom.name}' file='${custom.file}' key=${custom.key} notes=$usage keys=${keys.distinct().sorted()}")
        }

        // 模拟手机端只有最新索引的环境：钉死 34
        val resolution = AssetIndexBank.resolve(
            needed = song.usedInstruments,
            gameHome = gameHome,
            pinnedVersion = "34",
            customInstruments = song.customInstruments
        )
        val customs = resolution.sounds.filter { it.instrument >= NbsInstrument.VANILLA_COUNT }
        println("pinned 34: resolved=${resolution.sounds.size - customs.size} custom=${customs.map { it.instrument - NbsInstrument.VANILLA_COUNT }}")
        customs.forEach { s -> println("  custom[${s.instrument - NbsInstrument.VANILLA_COUNT}] -> ${s.assetKey} @${s.versionId} exists=${s.file.isFile}") }

        // 时间线 + 渲染：自定义乐器事件应实际触发且产生非零输出
        val sample = DecodedSample(FloatArray(48_000) { 0.6f }, 48_000)
        val samples = HashMap<Int, DecodedSample?>()
        song.usedInstruments.forEach { samples[it.id] = sample }
        customs.forEach { s -> samples[s.instrument] = sample }
        val timeline = buildTimeline(song, resolution.sounds.associateBy { it.instrument })
        val customEvents = timeline.eventsByTick.sumOf { arr ->
            arr?.count { it.instrument >= NbsInstrument.VANILLA_COUNT } ?: 0
        }
        println("timeline custom events: $customEvents")

        val core = NbsMixerCore({}, NbsMixerCore.DEFAULT_MAX_VOICES)
        core.handleCommand(LoadCommand(timeline, samples, autoPlay = true))
        val out = ShortArray(SongTimeline.BLOCK_FRAMES * 2)
        var blocks = 0
        val maxBlocks = (timeline.endFrame / SongTimeline.BLOCK_FRAMES).toInt() + 30
        while (core.mixState != MixState.FINISHED && blocks < maxBlocks) {
            core.renderBlock(out)
            blocks++
        }
        println("triggered=${core.triggeredNotes}, totalEvents=${timeline.eventsByTick.sumOf { it?.size ?: 0 }}")
        assert(customEvents > 0) { "自定义乐器没有产生任何时间线事件" }
    }
}
