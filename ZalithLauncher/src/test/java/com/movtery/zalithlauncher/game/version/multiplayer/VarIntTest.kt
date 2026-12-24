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

package com.movtery.zalithlauncher.game.version.multiplayer

import io.ktor.utils.io.ByteReadChannel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class VarIntTest {

    @Test
    fun testReadMCStringNormal() {
        val bytes = buildPacket { writeMCString("{\"version\":{\"name\":\"1.21\",\"protocol\":767}}") }
        runBlocking {
            assertEquals(
                "{\"version\":{\"name\":\"1.21\",\"protocol\":767}}",
                ByteReadChannel(bytes).readMCString()
            )
        }
    }

    @Test
    fun testReadMCStringNegativeLengthRejected() {
        //长度为 -1 的 VarInt 编码，不应尝试按负数分配内存
        val bytes = buildPacket { writeVarInt(-1) }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { ByteReadChannel(bytes).readMCString() }
        }
    }

    @Test
    fun testReadMCStringOversizedLengthRejected() {
        //只给出超大长度、不给内容，应在分配内存前就被拒绝
        val bytes = buildPacket { writeVarInt(MAX_MC_STRING_LENGTH + 1) }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { ByteReadChannel(bytes).readMCString() }
        }
    }

    @Test
    fun testReadMCStringExceedsPacketLimitRejected() {
        val bytes = buildPacket { writeMCString("0123456789") }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { ByteReadChannel(bytes).readMCString(maxLength = 4) }
        }
    }
}
