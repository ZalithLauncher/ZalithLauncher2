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

package com.movtery.zalithlauncher.utils.file

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.jackhuang.hmcl.util.DigestUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileTest {

    @Test
    fun testCalculateFileSha1() {
        val file = File("F:\\Download\\geckolib-forge-1.21.8-5.2.2.jar")
        runBlocking(Dispatchers.IO) {
            val sha11 = calculateFileSha1(file)
            println("sha1 1 = $sha11")
            val sha12 = DigestUtils.digestToString("SHA-1", file.toPath())
            println("sha1 2 = $sha12")
        }
    }

    @Test
    fun testFindRedundantFilesEmptyTargetDeletesNothing() {
        val sourceFiles = listOf(
            File("assets/objects/ab/abcdef"),
            File("assets/indexes/1.21.json")
        )
        runBlocking {
            //目标集为空（版本列表未就绪）时不应把任何文件判为冗余
            assertTrue(findRedundantFiles(sourceFiles, emptyList()).isEmpty())
        }
    }

    @Test
    fun testFindRedundantFilesProtectedFilesAreKept() {
        val usedFile = File("assets/objects/ab/abcdef")
        val indexFile = File("assets/indexes/1.21.json")
        val redundantFile = File("assets/objects/cd/ghijkl")
        runBlocking {
            val redundant = findRedundantFiles(
                sourceFiles = listOf(usedFile, indexFile, redundantFile),
                targetFiles = listOf(usedFile),
                protectedFiles = listOf(indexFile)
            )
            assertEquals(listOf(redundantFile), redundant)
        }
    }
}