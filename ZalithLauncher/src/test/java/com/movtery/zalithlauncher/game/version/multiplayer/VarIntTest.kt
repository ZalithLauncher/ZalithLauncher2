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
import io.ktor.utils.io.core.writeFully
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class VarIntTest {

    @Test
    fun `frame length accepts up to three bytes`() {
        //单字节
        assertEquals(1, lengthOf(0x01))
        //两字节
        assertEquals(128, lengthOf(0x80, 0x01))
        //三字节所能表示的上限
        assertEquals(2097151, lengthOf(0xFF, 0xFF, 0x7F))
    }

    @Test
    fun `zero frame length is rejected`() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { ByteReadChannel(bytes(0x00)).readPacketFrame() }
        }
    }

    @Test
    fun `frame length wider than 21 bits is rejected`() {
        //第四个字节仍带续位标志
        assertThrows(IllegalStateException::class.java) {
            runBlocking { ByteReadChannel(bytes(0x80, 0x80, 0x80, 0x00)).readPacketFrame() }
        }
    }

    @Test
    fun `truncated frame header fails`() {
        //带续位标志却已到流末尾
        assertThrows(IOException::class.java) {
            runBlocking { ByteReadChannel(bytes(0x80)).readPacketFrame() }
        }
    }

    @Test
    fun `string is read as length prefixed utf8`() {
        val json = """{"version":{"name":"1.21","protocol":767}}"""
        val reader = readerOf(bytes(0x00), varInt(json.toByteArray().size), json.toByteArray())

        assertEquals(json, runBlocking { reader.readString() })
        assertEquals(0, reader.remaining)
    }

    @Test
    fun `negative string length is rejected`() {
        val reader = readerOf(bytes(0x00), varInt(-1))

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { reader.readString() }
        }
    }

    @Test
    fun `string longer than the max byte count is rejected`() {
        val reader = readerOf(bytes(0x00), varInt(Int.MAX_VALUE))

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { reader.readString() }
        }
    }

    @Test
    fun `string longer than the frame is rejected`() {
        //帧内只有包 id 与长度前缀
        val reader = readerOf(bytes(0x00), varInt(100))

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { reader.readString() }
        }
    }

    @Test
    fun `string longer than max chars is rejected after decoding`() {
        val text = "a".repeat(10)
        val reader = readerOf(bytes(0x00), varInt(text.length), text.toByteArray())

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { reader.readString(maxChars = 4) }
        }
    }

    @Test
    fun `max chars limit is inclusive`() {
        val within = "a".repeat(MAX_STRING_LENGTH)
        val beyond = within + "a"

        assertEquals(
            within,
            runBlocking { readerOf(bytes(0x00), varInt(within.length), within.toByteArray()).readString() }
        )
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { readerOf(bytes(0x00), varInt(beyond.length), beyond.toByteArray()).readString() }
        }
    }

    @Test
    fun `trailing bytes in frame are detected`() {
        val reader = readerOf(bytes(0x00), varInt(2), bytes(0x61, 0x62, 0x00))

        assertEquals("ab", runBlocking { reader.readString() })
        assertThrows(IllegalStateException::class.java) {
            reader.ensureConsumed("test_packet")
        }
    }

    @Test
    fun `long read stays within the frame`() {
        //包 id 之后只有 4 个字节
        val reader = readerOf(bytes(0x01, 0x00, 0x00, 0x00, 0x00))

        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { reader.readLong() }
        }
    }

    private fun lengthOf(vararg header: Int): Int = runBlocking {
        ByteReadChannel(bytes(*header)).readPacketFrame().length
    }

    /** 把数据包内容包进一帧，读掉包 id 后返回读取器 */
    private fun readerOf(vararg content: ByteArray): PacketReader = runBlocking {
        val packet = buildPacket { content.forEach { writeFully(it) } }
        val channel = ByteReadChannel(buildPacket { writeVarInt(packet.size); writeFully(packet) })
        channel.readPacketFrame().also { it.readVarInt() }
    }

    private fun varInt(value: Int): ByteArray = buildPacket { writeVarInt(value) }

    private fun bytes(vararg values: Int): ByteArray = values.map(Int::toByte).toByteArray()
}
