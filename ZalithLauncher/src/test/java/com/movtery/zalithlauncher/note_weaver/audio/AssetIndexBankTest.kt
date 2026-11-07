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
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.File

class AssetIndexBankTest {

    private lateinit var gameHome: File

    @Before
    fun setUp() {
        gameHome = File(System.getProperty("java.io.tmpdir"), "nbs-index-test-${System.nanoTime()}")
        File(gameHome, "assets/indexes").mkdirs()
    }

    @After
    fun tearDown() {
        gameHome.deleteRecursively()
    }

    @Test
    fun `resolves instruments degrading from high to low version`() {
        writeIndex(
            "1.21",
            objects = mapOf("minecraft/sounds/note/harp.ogg" to "aa11")
        )
        writeIndex(
            "1.12",
            objects = mapOf("minecraft/sounds/note/bass.ogg" to "cc33")
        )
        writeObject("aa11")
        writeObject("cc33")

        val resolution = AssetIndexBank.resolve(
            needed = listOf(NbsInstrument.HARP, NbsInstrument.BASS),
            gameHome = gameHome.absolutePath
        )

        assertTrue(resolution.missing.isEmpty())
        val harp = resolution.sounds.first { it.instrument == NbsInstrument.HARP.id }
        assertEquals("1.21", harp.versionId)
        assertEquals("minecraft/sounds/note/harp.ogg", harp.assetKey)
        // 1.21 索引没有贝斯键，降级到 1.12 的同布局键位
        val bass = resolution.sounds.first { it.instrument == NbsInstrument.BASS.id }
        assertEquals("1.12", bass.versionId)
        assertEquals("minecraft/sounds/note/bass.ogg", bass.assetKey)
    }

    @Test
    fun `pinned version restricts resolution to that index`() {
        writeIndex(
            "1.21",
            objects = mapOf("minecraft/sounds/note/harp.ogg" to "aa11")
        )
        writeIndex(
            "1.12",
            objects = mapOf("minecraft/sounds/note/harp.ogg" to "bb22")
        )
        writeObject("aa11")
        writeObject("bb22")

        val resolution = AssetIndexBank.resolve(
            needed = listOf(NbsInstrument.HARP),
            gameHome = gameHome.absolutePath,
            pinnedVersion = "1.12"
        )

        assertTrue(resolution.missing.isEmpty())
        assertEquals("1.12", resolution.sounds.single().versionId)
    }

    @Test
    fun `pinned nonexistent version resolves nothing`() {
        writeIndex(
            "1.21",
            objects = mapOf("minecraft/sounds/note/harp.ogg" to "aa11")
        )
        writeObject("aa11")

        val resolution = AssetIndexBank.resolve(
            needed = listOf(NbsInstrument.HARP),
            gameHome = gameHome.absolutePath,
            pinnedVersion = "9.99"
        )

        assertTrue(resolution.sounds.isEmpty())
        assertEquals(setOf(NbsInstrument.HARP.id), resolution.missing)
    }

    @Test
    fun `missing object file falls back to older index`() {
        writeIndex(
            "1.21",
            objects = mapOf(
                "minecraft/sounds/note/bass.ogg" to "ee55", // 文件缺失
                "minecraft/sounds/note/harp.ogg" to "aa11"
            )
        )
        writeIndex(
            "1.12",
            objects = mapOf("minecraft/sounds/note/bass.ogg" to "ff66")
        )
        writeObject("aa11")
        writeObject("ff66")

        val resolution = AssetIndexBank.resolve(
            needed = listOf(NbsInstrument.BASS, NbsInstrument.HARP, NbsInstrument.GUITAR),
            gameHome = gameHome.absolutePath
        )

        // 1.21 的贝斯文件不存在，降级取 1.12
        val bass = resolution.sounds.first { it.instrument == NbsInstrument.BASS.id }
        assertEquals("1.12", bass.versionId)
        assertEquals("1.21", resolution.sounds.first { it.instrument == NbsInstrument.HARP.id }.versionId)
        // 吉他音源在任何索引里都不存在
        assertEquals(setOf(NbsInstrument.GUITAR.id), resolution.missing)
    }

    @Test
    fun `indexes are sorted from high to low version`() {
        writeIndex("legacy", objects = mapOf("sounds/note/harp.ogg" to "dd44"), virtual = true)
        writeIndex("1.7", objects = emptyMap())
        writeIndex("1.12", objects = emptyMap())
        writeIndex("1.21", objects = emptyMap())
        writeIndex("36", objects = emptyMap())
        writeIndex("17", objects = emptyMap())

        val versions = AssetIndexBank.listTaggedIndexes(gameHome.absolutePath).map { it.versionId }

        // 纯数字资源索引 id 按数值从大到小，其次正式版本号从高到低，别名压底
        assertEquals(listOf("36", "17", "1.21", "1.12", "1.7", "legacy"), versions)
    }

    @Test
    fun `virtual index keys are matched without minecraft prefix`() {
        writeIndex(
            "legacy",
            objects = mapOf("sounds/note/harp.ogg" to "dd44"),
            virtual = true
        )
        writeVirtualFile("sounds/note/harp.ogg")

        val resolution = AssetIndexBank.resolve(
            needed = listOf(NbsInstrument.HARP),
            gameHome = gameHome.absolutePath
        )

        assertTrue(resolution.missing.isEmpty())
        val harp = resolution.sounds.single()
        assertEquals("legacy", harp.versionId)
        assertEquals("sounds/note/harp.ogg", harp.assetKey)
        assertEquals(File(gameHome, "assets/sounds/note/harp.ogg"), harp.file)
    }

    @Test
    fun `custom instruments resolve through sounds json and paths`() {
        // 新版本索引：sounds.json 只有 portal 事件，且无 dig 旧路径文件
        writeIndex(
            "36",
            objects = mapOf(
                "minecraft/sounds.json" to "aa11",
                "minecraft/sounds/portal/trigger.ogg" to "bb22",
                "minecraft/sounds/note/harp.ogg" to "cc33"
            )
        )
        // 旧版本索引：orb 事件存在，且有老资源路径 dig/sand1.ogg
        writeIndex(
            "1.12",
            objects = mapOf(
                "minecraft/sounds.json" to "dd44",
                "minecraft/sounds/random/orb.ogg" to "ee55",
                "minecraft/sounds/dig/sand1.ogg" to "ff66"
            )
        )
        File(gameHome, "assets/objects/aa/aa11").apply { parentFile.mkdirs() }
            .writeText("""{"block.portal.trigger": {"sounds": ["portal/trigger"]}}""")
        writeObject("bb22")
        writeObject("cc33")
        File(gameHome, "assets/objects/dd/dd44").apply { parentFile.mkdirs() }
            .writeText("""{"entity.experience_orb.pickup": {"sounds": ["random/orb"]}}""")
        writeObject("ee55")
        writeObject("ff66")

        val customs = listOf(
            // 官方风格：name/file 都是声音事件名
            NbsCustomInstrument(0, "entity.experience_orb.pickup", "Custom/entity.experience_orb.pickup.ogg", 45, 1),
            NbsCustomInstrument(1, "block.portal.trigger", "Custom/block.portal.trigger.ogg", 45, 1),
            // 社区风格：file 是老资源路径（带命名空间前缀）
            NbsCustomInstrument(2, "Sand", "minecraft/dig/sand1.ogg", 45, 1),
            // 无有效声明：静音跳过
            NbsCustomInstrument(3, "Stone", "", 45, 1)
        )

        val resolution = AssetIndexBank.resolve(
            needed = listOf(NbsInstrument.HARP),
            gameHome = gameHome.absolutePath,
            customInstruments = customs
        )

        // name 事件名在旧版本 sounds.json 命中
        val orb = customSound(resolution, 0)
        assertEquals("minecraft/sounds/random/orb.ogg", orb.assetKey)
        assertEquals("1.12", orb.versionId)
        assertEquals(NbsInstrument.VANILLA_COUNT, orb.instrument)
        // file 事件名在新版本 sounds.json 命中
        assertEquals("36", customSound(resolution, 1).versionId)
        // file 路径剥掉命名空间前缀后在旧版本索引命中
        val sand = customSound(resolution, 2)
        assertEquals("minecraft/sounds/dig/sand1.ogg", sand.assetKey)
        assertEquals("1.12", sand.versionId)
        assertTrue(resolution.sounds.none { it.instrument == NbsInstrument.VANILLA_COUNT + 3 })
    }

    @Test
    fun `custom instrument with namespaced event name resolves`() {
        writeIndex(
            "36",
            objects = mapOf(
                "minecraft/sounds.json" to "aa11",
                "minecraft/sounds/portal/trigger.ogg" to "bb22"
            )
        )
        File(gameHome, "assets/objects/aa/aa11").apply { parentFile.mkdirs() }
            .writeText("""{"block.portal.trigger": {"sounds": ["portal/trigger"]}}""")
        writeObject("bb22")

        val resolution = AssetIndexBank.resolve(
            needed = emptyList(),
            gameHome = gameHome.absolutePath,
            customInstruments = listOf(
                NbsCustomInstrument(0, "minecraft:block.portal.trigger", "Custom/block.portal.trigger.ogg", 45, 1)
            )
        )

        assertEquals(
            "minecraft/sounds/portal/trigger.ogg",
            resolution.sounds.firstOrNull { it.instrument == NbsInstrument.VANILLA_COUNT }?.assetKey
        )
    }

    @Test
    fun `custom instrument falls back to older index for renamed event`() {
        // 1.13 扁平化把 entity.firework.blast_far 改名为 entity.firework_rocket.blast_far：
        // 不做硬编码别名，靠多版本索引池降级回退到旧索引解析
        writeIndex(
            "36",
            objects = mapOf(
                "minecraft/sounds.json" to "aa11",
                "minecraft/sounds/entity/firework_rocket/blast_far.ogg" to "bb22"
            )
        )
        writeIndex(
            "1.12",
            objects = mapOf(
                "minecraft/sounds.json" to "cc33",
                "minecraft/sounds/fireworks/blast_far1.ogg" to "dd44"
            )
        )
        File(gameHome, "assets/objects/aa/aa11").apply { parentFile.mkdirs() }
            .writeText("""{"entity.firework_rocket.blast_far": {"sounds": ["entity/firework_rocket/blast_far"]}}""")
        writeObject("bb22")
        File(gameHome, "assets/objects/cc/cc33").apply { parentFile.mkdirs() }
            .writeText("""{"entity.firework.blast_far": {"sounds": ["fireworks/blast_far1"]}}""")
        writeObject("dd44")

        val resolution = AssetIndexBank.resolve(
            needed = emptyList(),
            gameHome = gameHome.absolutePath,
            customInstruments = listOf(
                NbsCustomInstrument(0, "entity.firework.blast_far", "Custom/entity.firework.blast_far.ogg", 45, 1)
            )
        )

        // 旧事件名在新索引查不到，降级到 1.12 命中
        val blast = resolution.sounds.firstOrNull { it.instrument == NbsInstrument.VANILLA_COUNT }
        assertEquals("1.12", blast?.versionId)
        assertEquals("minecraft/sounds/fireworks/blast_far1.ogg", blast?.assetKey)
    }

    private fun customSound(resolution: SoundResolution, customIndex: Int): InstrumentSound =
        resolution.sounds.first { it.instrument == NbsInstrument.VANILLA_COUNT + customIndex }

    private fun writeIndex(name: String, objects: Map<String, String>, virtual: Boolean = false) {
        val entries = objects.entries.joinToString(",") { (key, hash) ->
            """"$key": {"hash": "$hash", "size": 1}"""
        }
        val json = """{"objects": {$entries}, "virtual": $virtual}"""
        File(gameHome, "assets/indexes/$name.json").writeText(json)
    }

    private fun writeObject(hash: String) {
        File(gameHome, "assets/objects/${hash.take(2)}/$hash").apply {
            parentFile.mkdirs()
            writeText("ogg")
        }
    }

    private fun writeVirtualFile(key: String) {
        File(gameHome, "assets/$key").apply {
            parentFile.mkdirs()
            writeText("ogg")
        }
    }
}
