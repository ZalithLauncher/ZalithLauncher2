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

package com.movtery.zalithlauncher.components.jre

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.nio.file.Files

class JnaNativesTest {
    private val temporaryRoots = mutableListOf<File>()

    @After
    fun cleanUp() {
        temporaryRoots.forEach { it.deleteRecursively() }
        temporaryRoots.clear()
    }

    @Test
    fun `mojang suffix is removed without changing the library version`() {
        val libraryVersion = "5.19.1-mojang"

        assertEquals("5.19.1", resolveJnaNativeVersion(libraryVersion))
        assertEquals("5.19.1-mojang", libraryVersion)
    }

    @Test
    fun `other versions remain unchanged`() {
        assertEquals("5.19.1", resolveJnaNativeVersion("5.19.1"))
        assertEquals("5.19.1-mojang-hotfix", resolveJnaNativeVersion("5.19.1-mojang-hotfix"))
        assertEquals("5.19.1-MOJANG", resolveJnaNativeVersion("5.19.1-MOJANG"))
    }

    @Test
    fun `mojang library uses the base native directory`() {
        val root = temporaryRoot()
        val expected = nativeFile(root, "5.19.1", "native").parentFile

        assertEquals(expected, findJnaNativeDir(root, "5.19.1-mojang"))
        assertEquals(expected, findJnaNativeDir(root, "5.19.1"))
    }

    @Test
    fun `directory without native library returns null`() {
        val root = temporaryRoot()
        File(root, "5.19.1").mkdirs()

        assertNull(findJnaNativeDir(root, "5.19.1-mojang"))
    }

    @Test
    fun `empty native library returns null`() {
        val root = temporaryRoot()
        nativeFile(root, "5.19.1", "")

        assertNull(findJnaNativeDir(root, "5.19.1-mojang"))
    }

    @Test
    fun `missing base directory returns null`() {
        assertNull(findJnaNativeDir(temporaryRoot(), "5.19.1-mojang"))
    }

    @Test
    fun `bundled native is preferred over downloaded native`() {
        val bundledRoot = temporaryRoot()
        val downloadRoot = temporaryRoot()
        val expected = nativeFile(bundledRoot, "5.19.1", "bundled").parentFile
        nativeFile(downloadRoot, "5.19.1", "downloaded")

        val selected = findJnaNativeDir(bundledRoot, "5.19.1-mojang")
            ?: findJnaNativeDir(downloadRoot, "5.19.1-mojang")

        assertEquals(expected, selected)
    }

    @Test
    fun `downloaded native is used when bundled native is missing`() {
        val bundledRoot = temporaryRoot()
        val downloadRoot = temporaryRoot()
        val expected = nativeFile(downloadRoot, "5.19.1", "downloaded").parentFile

        val selected = findJnaNativeDir(bundledRoot, "5.19.1-mojang")
            ?: findJnaNativeDir(downloadRoot, "5.19.1-mojang")

        assertEquals(expected, selected)
    }

    private fun temporaryRoot(): File {
        return Files.createTempDirectory("jna-natives-test").toFile().also(temporaryRoots::add)
    }

    private fun nativeFile(root: File, version: String, content: String): File {
        return File(root, "$version/libjnidispatch.so").apply {
            parentFile?.mkdirs()
            writeText(content)
        }
    }
}
