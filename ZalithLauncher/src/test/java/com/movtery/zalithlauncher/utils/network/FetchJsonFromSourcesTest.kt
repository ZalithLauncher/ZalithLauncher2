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

package com.movtery.zalithlauncher.utils.network

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class FetchJsonFromSourcesTest {

    @Test
    fun `returns the first success without touching the rest`() = runBlocking<Unit> {
        var secondCalled = false
        val sources = listOf(
            NamedTextSource("first") { "1" },
            NamedTextSource("second") { secondCalled = true; "" }
        )

        assertEquals(1, fetchJsonFromSources(sources, Int.serializer()))
        assertFalse(secondCalled)
    }

    @Test
    fun `falls back to the next source when fetching fails`() = runBlocking<Unit> {
        val sources = listOf(
            NamedTextSource("first") { throw IOException("boom") },
            NamedTextSource("second") { "2" }
        )

        assertEquals(2, fetchJsonFromSources(sources, Int.serializer()))
    }

    @Test
    fun `falls back to the next source when the body is not json`() = runBlocking<Unit> {
        val sources = listOf(
            NamedTextSource("first") { "<html>verification page</html>" },
            NamedTextSource("second") { "3" }
        )

        assertEquals(3, fetchJsonFromSources(sources, Int.serializer()))
    }

    @Test
    fun `throws the last exception when every source fails`() = runBlocking<Unit> {
        val last = IOException("last")
        val sources = listOf(
            NamedTextSource("first") { throw IOException("first") },
            NamedTextSource("second") { throw last }
        )

        val failure = runCatching { fetchJsonFromSources(sources, Int.serializer()) }.exceptionOrNull()

        //协程在调试模式下会复制可序列化的异常，因此按类型和内容断言
        assertTrue(failure is IOException)
        assertEquals("last", failure?.message)
    }

    @Test
    fun `rethrows cancellation without trying the next source`() = runBlocking<Unit> {
        var secondCalled = false
        val sources = listOf(
            NamedTextSource("first") { throw CancellationException("cancelled") },
            NamedTextSource("second") { secondCalled = true; "" }
        )

        val failure = runCatching { fetchJsonFromSources(sources, Int.serializer()) }.exceptionOrNull()

        assertTrue(failure is CancellationException)
        assertFalse(secondCalled)
    }
}
