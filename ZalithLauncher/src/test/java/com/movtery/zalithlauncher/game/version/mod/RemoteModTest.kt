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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun keyStaysStableAcrossEnableAndDisable() {
        val (localMod, mod) = newMod("a.jar", "A")
        val initialKey = mod.key
        assertEquals(File(dir, "a.jar").absolutePath, initialKey)

        //禁用会重命名文件追加 .disabled 后缀，但 key 必须保持不变（LazyColumn 锚定依赖它）
        localMod.disable()
        assertTrue(File(dir, "a.jar.disabled").exists())
        assertEquals("a.jar.disabled", mod.file.name)
        assertEquals(initialKey, mod.key)

        localMod.enable()
        assertTrue(File(dir, "a.jar").exists())
        assertEquals(initialKey, mod.key)
    }

    @Test
    fun fileDelegatesToLocalMod() {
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
