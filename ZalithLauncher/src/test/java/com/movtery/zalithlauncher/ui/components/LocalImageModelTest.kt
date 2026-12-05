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

package com.movtery.zalithlauncher.ui.components

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class LocalImageModelTest {
    private val tempDir: File = File(
        System.getProperty("java.io.tmpdir"),
        "zl-local-image-test-${System.nanoTime()}"
    ).apply { mkdirs() }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun missingFileHasNoModel() {
        val file = File(tempDir, "missing.png")
        assertNull(localImageModelOf(file))
        assertNull(localImageModelOf(null))
    }

    @Test
    fun unchangedFileKeepsCacheKey() {
        val file = File(tempDir, "icon.png").apply { writeText("content") }
        val first = localImageModelOf(file)
        val second = localImageModelOf(file)

        assertNotNull(first)
        assertEquals(first, second)
        assertEquals(first!!.cacheKey, second!!.cacheKey)
    }

    @Test
    fun rewrittenFileChangesCacheKey() {
        val file = File(tempDir, "icon.png").apply { writeText("a") }
        val before = localImageModelOf(file)!!

        //内容长度改变，元数据必然变化
        file.writeText("longer content")
        val after = localImageModelOf(file)!!

        assertNotEquals(before.cacheKey, after.cacheKey)
    }

    @Test
    fun notifyChangedInvalidatesCacheKeyEvenIfMetadataIsUnchanged() {
        val file = File(tempDir, "pointer.image").apply { writeText("same") }
        //固定时间戳，模拟元数据没有变化的覆盖（如保留 mtime 的复制）
        file.setLastModified(FIXED_TIMESTAMP)
        val before = localImageModelOf(file)!!
        assertEquals(FIXED_TIMESTAMP, before.lastModified)

        LocalFileRevisions.notifyChanged(file)
        file.setLastModified(FIXED_TIMESTAMP)
        val after = localImageModelOf(file)!!

        assertEquals(before.revision + 1L, after.revision)
        assertNotEquals(before.cacheKey, after.cacheKey)
    }

    @Test
    fun revalidateAllOnlyRereadsMetadata() {
        val file = File(tempDir, "background.file").apply { writeText("image") }
        val before = localImageModelOf(file)!!

        LocalFileRevisions.revalidateAll()
        val after = localImageModelOf(file)!!

        //未通知内容变化，缓存键应保持稳定，避免无谓的重新解码
        assertEquals(before.cacheKey, after.cacheKey)
    }

    private companion object {
        const val FIXED_TIMESTAMP = 1_600_000_000_000L
    }
}
