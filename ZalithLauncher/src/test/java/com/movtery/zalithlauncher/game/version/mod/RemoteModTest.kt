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

package com.movtery.zalithlauncher.game.version.mod

import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RemoteModTest {
    private lateinit var dir: File

    @Before
    fun setup() {
        dir = Files.createTempDirectory("remote-mod-test").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun newMod(fileName: String, name: String): Pair<LocalMod, RemoteMod> {
        val file = File(dir, fileName).apply { writeText(fileName) }
        val localMod = LocalMod(
            modFile = file,
            fileSize = file.length(),
            id = name,
            loader = ModLoader.UNKNOWN,
            name = name,
            authors = emptyList(),
            checkRemote = false
        )
        return localMod to RemoteMod(localMod)
    }

    @Test
    fun keyFollowsFileRename() = runBlocking {
        val (localMod, mod) = newMod("a.jar", "A")
        assertEquals(File(dir, "a.jar").absolutePath, mod.key)

        //禁用会重命名文件追加 .disabled 后缀，key 随新路径变化（列表内唯一性优先于切换稳定性）
        localMod.disable()
        assertTrue(File(dir, "a.jar.disabled").exists())
        assertEquals("a.jar.disabled", mod.file.name)
        assertEquals(File(dir, "a.jar.disabled").absolutePath, mod.key)

        localMod.enable()
        assertTrue(File(dir, "a.jar").exists())
        assertEquals(File(dir, "a.jar").absolutePath, mod.key)
    }

    @Test
    fun coexistingTwinFilesHaveDistinctKeys() {
        val (_, enabled) = newMod("a.jar", "A")
        val (_, disabled) = newMod("a.jar.disabled", "A disabled")
        assertFalse(enabled.key.equals(disabled.key, ignoreCase = true))
    }

    @Test
    fun enableMergesIntoIdenticalExistingFile() = runBlocking {
        //禁用模组后重新下载同内容的同名模组，启用时应并入已有文件而不是覆盖或并存
        val (localMod, mod) = newMod("sodium.jar", "Sodium")
        localMod.disable()
        File(dir, "sodium.jar").writeText("sodium.jar") //重新下载的同内容文件

        val removed = localMod.enable()

        //被并入的条目按其原路径从列表移除，本地状态在移除前保持不变
        assertEquals(File(dir, "sodium.jar.disabled"), removed)
        assertEquals(File(dir, "sodium.jar.disabled"), mod.file)
        assertTrue(File(dir, "sodium.jar").exists())
        assertFalse(File(dir, "sodium.jar.disabled").exists())
    }

    @Test
    fun enableKeepsBothWhenExistingFileDiffers() = runBlocking {
        //同名但内容不同时，参照文件管理器的规则追加序号另存，两个文件都保留
        val (localMod, mod) = newMod("sodium.jar", "Sodium")
        localMod.disable()
        File(dir, "sodium.jar").writeText("another sodium")

        val removed = localMod.enable()

        assertNull(removed)
        assertEquals(File(dir, "sodium (1).jar"), mod.file)
        assertTrue(File(dir, "sodium.jar").exists())
        assertTrue(File(dir, "sodium (1).jar").exists())
    }

    @Test
    fun disableMergesIntoIdenticalExistingDisabledFile() = runBlocking {
        //同内容模组的禁用文件已存在时，再次禁用应直接并入
        val (firstLocal, _) = newMod("sodium.jar", "Sodium")
        firstLocal.disable() //sodium.jar → sodium.jar.disabled

        val (secondLocal, _) = newMod("sodium.jar", "Sodium 2") //重新下载的同内容文件
        val removed = secondLocal.disable()

        assertEquals(File(dir, "sodium.jar"), removed)
        assertTrue(File(dir, "sodium.jar.disabled").exists())
        assertFalse(File(dir, "sodium.jar").exists())
    }

    @Test
    fun disableKeepsBothWhenExistingDisabledFileDiffers() = runBlocking {
        val (firstLocal, _) = newMod("sodium.jar", "Sodium")
        firstLocal.disable()

        val (secondLocal, secondMod) = newMod("sodium.jar", "Sodium 2")
        File(dir, "sodium.jar").writeText("another sodium") //内容不同

        val removed = secondLocal.disable()

        assertNull(removed)
        assertEquals(File(dir, "sodium.jar (1).disabled"), secondMod.file)
        assertTrue(File(dir, "sodium.jar.disabled").exists())
        assertTrue(File(dir, "sodium.jar (1).disabled").exists())
    }

    @Test
    fun fileDelegatesToLocalMod() = runBlocking {
        val (localMod, mod) = newMod("b.jar", "B")
        assertEquals(localMod.file, mod.file)
        localMod.disable()
        assertEquals(localMod.file, mod.file)
    }

    @Test
    fun matchesQueryUsesFileNameAndModName() {
        val (_, mod) = newMod("sodium.jar", "Sodium")
        assertTrue(mod.matchesQuery("sodium", null))
        assertTrue(mod.matchesQuery("SODIUM.JAR", null))
        assertTrue(mod.matchesQuery("odi", null))
        assertFalse(mod.matchesQuery("lithium", null))
    }
}
