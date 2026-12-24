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
import io.ktor.utils.io.writeByte
import kotlinx.io.Buffer
import kotlinx.io.Sink
import kotlinx.io.readByteArray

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

suspend fun ByteReadChannel.readVarInt(): Int {
    var numRead = 0
    var result = 0
    var read: Int
    do {
        read = readByte().toInt() and 0xFF
        val value = read and 0x7F
        result = result or (value shl (7 * numRead))
        numRead++
        if (numRead > 5) error("VarInt too big")
    } while ((read and 0x80) != 0)
    return result
}

fun Sink.writeMCString(value: String) {
    val bytes = value.toByteArray(Charsets.UTF_8)
    writeVarInt(bytes.size)
    writeFully(bytes)
}

/**
 * 状态响应 JSON 字符串的最大字节数。
 * 正常服务器的状态响应（包含 64x64 favicon 的 base64）通常只有数 KB，
 * 1 MiB 已留有充足余量，同时避免恶意/故障服务器用超大长度触发 OOM。
 */
const val MAX_MC_STRING_LENGTH = 1024 * 1024

/**
 * 读取一个 Minecraft 协议字符串（VarInt 长度 + UTF-8 内容）。
 * @param maxLength 允许的最大字节数，长度为负数或超过上限时抛 [IllegalArgumentException]，
 * 而不是按服务器给出的长度直接分配内存。
 */
suspend fun ByteReadChannel.readMCString(maxLength: Int = MAX_MC_STRING_LENGTH): String {
    val length = readVarInt()
    require(length in 0..maxLength) {
        "Invalid MC string length: $length (allowed: 0..$maxLength)"
    }
    val bytes = ByteArray(length)
    readFully(bytes)
    return String(bytes, Charsets.UTF_8)
}

fun buildPacket(builder: Sink.() -> Unit): ByteArray =
    Buffer().apply(builder).build().readByteArray()