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
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.core.build
import io.ktor.utils.io.core.writeFully
import io.ktor.utils.io.readByte
import io.ktor.utils.io.readFully
import io.ktor.utils.io.readLong
import io.ktor.utils.io.writeByte
import kotlinx.io.Buffer
import kotlinx.io.Sink
import kotlinx.io.readByteArray

/** 协议字符串默认允许的最大字符数 */
const val MAX_STRING_LENGTH = 32767

/** 帧长度 VarInt 占用的最大字节数，即帧长度不超过 21 位 */
private const val MAX_FRAME_LENGTH_BYTES = 3

suspend fun ByteWriteChannel.writeVarInt(value: Int) {
    var v = value
    while (true) {
        if ((v and 0x7F.inv()) == 0) {
            writeByte(v.toByte())
            return
        }
        writeByte(((v and 0x7F) or 0x80).toByte())
        v = v ushr 7
    }
}

fun Sink.writeVarInt(value: Int) {
    var v = value
    while (true) {
        if ((v and 0x7F.inv()) == 0) {
            writeByte(v.toByte())
            return
        }
        writeByte(((v and 0x7F) or 0x80).toByte())
        v = v ushr 7
    }
}

fun Sink.writeMCString(value: String, maxChars: Int = MAX_STRING_LENGTH) {
    require(value.length <= maxChars) { "String too big (was ${value.length} characters, max $maxChars)" }
    val bytes = value.toByteArray(Charsets.UTF_8)
    writeVarInt(bytes.size)
    writeFully(bytes)
}

/**
 * 读取下一个数据包的帧头，返回在该帧内读取数据用的 [PacketReader]
 * 帧长度最多占 3 字节且不能为 0，否则抛出 [IllegalStateException]
 */
suspend fun ByteReadChannel.readPacketFrame(): PacketReader {
    var length = 0
    for (i in 0 until MAX_FRAME_LENGTH_BYTES) {
        val read = readByte().toInt() and 0xFF
        length = length or ((read and 0x7F) shl (7 * i))
        if (read and 0x80 == 0) {
            check(length != 0) { "Frame length cannot be zero" }
            return PacketReader(this, length)
        }
    }
    error("length wider than 21-bit")
}

/**
 * 数据包读取器：在长度已校验的单个帧内读取数据，并保证该帧被恰好读完
 */
class PacketReader internal constructor(
    private val channel: ByteReadChannel,
    /** 帧长度，不含帧头 */
    val length: Int
) {
    /** 帧内尚未读取的字节数 */
    var remaining: Int = length
        private set

    suspend fun readVarInt(): Int {
        var numRead = 0
        var result = 0
        var read: Int
        do {
            read = channel.readByte().toInt() and 0xFF
            remaining--
            val value = read and 0x7F
            result = result or (value shl (7 * numRead))
            numRead++
            if (numRead > 5) error("VarInt too big")
        } while ((read and 0x80) != 0)
        return result
    }

    /**
     * 读取带长度前缀的 UTF-8 字符串
     * @param maxChars 允许的最大字符数，字节数为负、超过该上限或超过帧内剩余字节时抛出 [IllegalArgumentException]
     */
    suspend fun readString(maxChars: Int = MAX_STRING_LENGTH): String {
        val maxBytes = maxChars * 3
        val byteLength = readVarInt()
        require(byteLength <= maxBytes) {
            "The received encoded string buffer length is longer than maximum allowed ($byteLength > $maxBytes)"
        }
        require(byteLength >= 0) { "The received encoded string buffer length is less than zero! Weird string!" }
        require(byteLength <= remaining) { "Not enough bytes in buffer, expected $byteLength, but got $remaining" }
        val bytes = ByteArray(byteLength)
        if (byteLength > 0) channel.readFully(bytes)
        remaining -= byteLength
        val string = String(bytes, Charsets.UTF_8)
        // 多字节字符会使字符数少于字节数，解码后才能按字符数校验
        require(string.length <= maxChars) {
            "The received string length is longer than maximum allowed (${string.length} > $maxChars)"
        }
        return string
    }

    suspend fun readLong(): Long {
        // 先确认帧内有足够的字节，避免越过帧边界读到后续数据包的内容
        require(remaining >= Long.SIZE_BYTES) { "Not enough bytes in buffer, expected ${Long.SIZE_BYTES}, but got $remaining" }
        remaining -= Long.SIZE_BYTES
        return channel.readLong()
    }

    /** 数据包读取完毕后调用，帧内不允许有剩余字节 */
    fun ensureConsumed(packetName: String) {
        check(remaining == 0) { "Packet $packetName was larger than I expected, found $remaining bytes extra" }
    }
}

fun buildPacket(builder: Sink.() -> Unit): ByteArray =
    Buffer().apply(builder).build().readByteArray()