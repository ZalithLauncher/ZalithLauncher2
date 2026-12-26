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

import com.movtery.zalithlauncher.game.version.multiplayer.description.StringDescription
import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writeLong
import java.net.URLEncoder
import java.util.concurrent.TimeoutException
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class ServerPingResult(
    val rawJson: String,
    val status: StatusResponse,
    /** 状态协议下测得的延迟；旧协议无法测量延迟，为 null */
    val pingMs: Long?,
    /** 旧协议（1.6 及以前）的响应；状态协议下为 null */
    val legacy: LegacyPing? = null
)

private const val HANDSHAKE_PACKET_ID = 0x00
private const val STATUS_REQUEST_PACKET_ID = 0x00
private const val STATUS_RESPONSE_PACKET_ID = 0x00
private const val PING_REQUEST_PACKET_ID = 0x01
private const val PONG_RESPONSE_PACKET_ID = 0x01
private const val STATUS_INTENT = 1
/** 握手包中 host 允许的最大长度 */
private const val MAX_HOST_LENGTH = 1024
/** 握手时使用的协议版本号 */
private const val PROTOCOL_VERSION = 779

/**
 * Ping 服务器，状态协议失败后回退到旧协议
 */
suspend fun pingServer(
    resolved: ResolvedServerAddress,
    protocolVersion: Int = PROTOCOL_VERSION,
    timeoutMillis: Long = 15000
): ServerPingResult {
    val startTime = TimeSource.Monotonic.markNow()

    // 状态协议失败时保留原因，随后回退到旧协议
    val failure = try {
        return pingStatus(resolved, protocolVersion, timeoutMillis)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        e
    }

    // 旧协议复用剩余的超时预算，整体耗时不超过 timeoutMillis
    val remainingMillis = timeoutMillis - startTime.elapsedNow().inWholeMilliseconds
    val legacy = if (remainingMillis <= 0L) {
        null
    } else {
        try {
            pingLegacyServer(resolved, remainingMillis)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    if (legacy != null) return legacy.toResult()

    throw failure
}

/** 使用状态协议（1.7 及之后）ping 服务器 */
private suspend fun pingStatus(
    resolved: ResolvedServerAddress,
    protocolVersion: Int,
    timeoutMillis: Long
): ServerPingResult = withContext(Dispatchers.IO) {
    withTimeoutOrNull(timeoutMillis.milliseconds) {
        SelectorManager(Dispatchers.IO).use { selector ->
            aSocket(selector)
                .tcp()
                .connect(resolved.hostName, resolved.port)
                .use { socket ->
                    val input = socket.openReadChannel()
                    val output = socket.openWriteChannel(autoFlush = true)

                    // ---------- Handshake ----------
                    val handshakeBytes = buildPacket {
                        writeVarInt(HANDSHAKE_PACKET_ID)
                        writeVarInt(protocolVersion)
                        writeMCString(handshakeHost(resolved), maxChars = MAX_HOST_LENGTH)
                        writeShort(resolved.port.toShort())
                        writeVarInt(STATUS_INTENT)
                    }
                    output.writeVarInt(handshakeBytes.size)
                    output.writeFully(handshakeBytes)

                    // ---------- Status Request ----------
                    output.writeVarInt(1) // Packet length
                    output.writeVarInt(STATUS_REQUEST_PACKET_ID)

                    // ---------- Status Response ----------
                    val response = input.readPacketFrame()
                    val responsePacketId = response.readVarInt()
                    require(responsePacketId == STATUS_RESPONSE_PACKET_ID) { "Invalid status packet id: $responsePacketId" }

                    val json = response.readString()
                    response.ensureConsumed("status_response")

                    // ---------- Ping / Pong ----------
                    val pingTime = System.currentTimeMillis()
                    output.writeVarInt(9) // Packet Length (1 byte for ID + 8 bytes for long)
                    output.writeVarInt(PING_REQUEST_PACKET_ID)
                    output.writeLong(pingTime)

                    // ---------- Pong Response ----------
                    val pong = input.readPacketFrame()
                    val pongPacketId = pong.readVarInt()
                    require(pongPacketId == PONG_RESPONSE_PACKET_ID) { "Invalid pong packet id: $pongPacketId" }
                    pong.readLong()
                    pong.ensureConsumed("pong_response")

                    val status = StatusResponse.parse(json)
                    ServerPingResult(json, status, System.currentTimeMillis() - pingTime)
                }
        }
    } ?: throw TimeoutException("Server ping timed out after ${timeoutMillis}ms: ${resolved.hostName}:${resolved.port}")
}

/**
 * 握手包中的 host：原始地址未经重定向时即解析出的主机名，否则为解析出的主机名并以 `_o` 属性附带原始地址
 */
internal fun handshakeHost(resolved: ResolvedServerAddress): String {
    val original = resolved.original
    if (original.host == resolved.hostName && original.port == resolved.port) {
        return resolved.hostName
    }
    val originAddress = URLEncoder.encode("${original.host}:${original.port}", Charsets.UTF_8.name())
    return "${resolved.hostName}?_o=$originAddress"
}

private fun LegacyPing.toResult(): ServerPingResult {
    return ServerPingResult(
        rawJson = "",
        status = StatusResponse(
            description = StringDescription(motd),
            players = Players(max = max, online = online),
            version = Version(name = gameVersion, protocol = protocolVersion)
        ),
        pingMs = null,
        legacy = this
    )
}
