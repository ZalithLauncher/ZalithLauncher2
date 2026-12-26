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

import com.movtery.zalithlauncher.utils.network.ServerAddress
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.writeFully
import io.ktor.utils.io.readByte
import io.ktor.utils.io.readFully
import io.ktor.utils.io.readShort
import io.ktor.utils.io.writeFully
import java.util.concurrent.TimeoutException
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.Sink

/** 旧协议 ping 的响应 */
data class LegacyPing(
    val protocolVersion: Int,
    val gameVersion: String,
    val motd: String,
    val online: Int,
    val max: Int
)

private const val GET_INFO_PACKET_ID = 254
private const val GET_INFO_PACKET_VERSION_1 = 1
private const val CUSTOM_PAYLOAD_PACKET_ID = 250
private const val CUSTOM_PAYLOAD_PACKET_PING_CHANNEL = "MC|PingHost"
private const val DISCONNECT_PACKET_ID = 255
private const val FAKE_PROTOCOL_VERSION = 127
private const val RESPONSE_SPLIT_LIMIT = 6

/**
 * 使用 1.6 及以前的旧协议 ping 服务器
 * @return 服务器以旧协议格式回应时非空，回应无法识别时为 null
 */
suspend fun pingLegacyServer(resolved: ResolvedServerAddress, timeoutMillis: Long): LegacyPing? = withContext(Dispatchers.IO) {
    withTimeoutOrNull(timeoutMillis.milliseconds) {
        SelectorManager(Dispatchers.IO).use { selector ->
            aSocket(selector)
                .tcp()
                .connect(resolved.hostName, resolved.port)
                .use { socket ->
                    val input = socket.openReadChannel()
                    val output = socket.openWriteChannel(autoFlush = true)

                    output.writeFully(buildLegacyRequest(resolved.original))

                    readLegacyResponse(input)
                }
        }
    } ?: throw TimeoutException("Legacy server ping timed out after ${timeoutMillis}ms: ${resolved.hostName}:${resolved.port}")
}

private fun buildLegacyRequest(address: ServerAddress): ByteArray {
    val payload = buildPacket {
        writeByte(FAKE_PROTOCOL_VERSION.toByte())
        writeLegacyString(address.getASCIIHost(""))
        writeInt(address.port)
    }
    return buildPacket {
        writeByte(GET_INFO_PACKET_ID.toByte())
        writeByte(GET_INFO_PACKET_VERSION_1.toByte())
        writeByte(CUSTOM_PAYLOAD_PACKET_ID.toByte())
        writeLegacyString(CUSTOM_PAYLOAD_PACKET_PING_CHANNEL)
        // 自定义载荷以 short 记录字节长度
        writeShort(payload.size.toShort())
        writeFully(payload)
    }
}

/** 旧协议字符串：short 字符数 + UTF-16BE 内容 */
private fun Sink.writeLegacyString(value: String) {
    writeShort(value.length.toShort())
    writeFully(value.toByteArray(Charsets.UTF_16BE))
}

private suspend fun readLegacyResponse(input: ByteReadChannel): LegacyPing? {
    // 首字节不是断线包则无法识别
    if (input.readByte() != DISCONNECT_PACKET_ID.toByte()) return null

    val response = readLegacyString(input)
    val parts = response.split("\u0000", limit = RESPONSE_SPLIT_LIMIT)
    // 仅识别以 §1 开头的格式，其后依次为协议版本、游戏版本、MOTD、在线人数、人数上限
    if (parts.size < RESPONSE_SPLIT_LIMIT || parts[0] != "§1") return null

    return LegacyPing(
        protocolVersion = parts[1].toIntOrNull() ?: 0,
        gameVersion = parts[2],
        motd = parts[3],
        online = parts[4].toIntOrNull() ?: -1,
        max = parts[5].toIntOrNull() ?: -1
    )
}

private suspend fun readLegacyString(input: ByteReadChannel): String {
    val charCount = input.readShort().toInt() and 0xFFFF
    val bytes = ByteArray(charCount * 2)
    if (bytes.isNotEmpty()) input.readFully(bytes)
    return String(bytes, Charsets.UTF_16BE)
}
