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

/** 端到端验证：真实 Minecraft assets 索引池 × 真实谱面语料的音源解析覆盖率 */
class NbsRealAssetsResolutionTest {

    private val gameHome = """D:\Game\Minecraft\.minecraft"""
    private val corpusDir = """D:\APP\Minecraft-Note-Block-Studio\Songs"""

    @Test
    fun `resolve all corpus songs against real asset indexes`() {
        val songs = File(corpusDir)
        assumeTrue("corpus dir not present", File(gameHome, "assets/indexes").isDirectory && songs.isDirectory)

        val indexes = AssetIndexBank.listTaggedIndexes(gameHome)
        println("=== indexes: ${indexes.joinToString { it.versionId + if (it.virtual) "(virtual)" else "" }} ===")

        val files = songs.listFiles { f -> f.name.endsWith(".nbs", ignoreCase = true) }!!.sortedBy { it.name }
        var allResolved = true
        for (file in files) {
            val song = NbsParser.parse(file)
            val resolution = AssetIndexBank.resolve(
                needed = song.usedInstruments,
                gameHome = gameHome,
                customInstruments = song.customInstruments
            )
            // file 为空的自定义乐器未声明音源（NBS 同样无法加载），只统计有实际声明的
            val customSlots = resolution.sounds.map { it.instrument }.toSet()
            val missingCustom = song.customInstruments
                .filter { it.file.isNotEmpty() }
                .filter { NbsInstrument.VANILLA_COUNT + it.index !in customSlots }
            val missingVanilla = resolution.missing.filter { it < NbsInstrument.VANILLA_COUNT }
            val missingVanillaText = if (missingVanilla.isNotEmpty()) {
                " MISSING vanilla: " + missingVanilla.joinToString { NbsInstrument.fromId(it)!!.soundName }
            } else ""
            val missingCustomText = if (missingCustom.isNotEmpty()) {
                " MISSING custom: " + missingCustom.joinToString { "'${it.name}'(${it.file})" }
            } else ""
            val vanillaResolved = resolution.sounds.count { it.instrument < NbsInstrument.VANILLA_COUNT }
            val customResolved = resolution.sounds.size - vanillaResolved
            println(
                "${file.name}: vanilla $vanillaResolved/${song.usedInstruments.size}, " +
                    "custom $customResolved/${song.customInstruments.size}" +
                    missingVanillaText + missingCustomText
            )
            if (resolution.missing.isNotEmpty()) allResolved = false
            // 声明了有效音源（file/name 非空）的自定义乐器必须全部解析成功
            if (missingCustom.isNotEmpty()) allResolved = false
        }
        assert(allResolved) { "存在未能解析的音源，详见测试输出" }
    }
}
