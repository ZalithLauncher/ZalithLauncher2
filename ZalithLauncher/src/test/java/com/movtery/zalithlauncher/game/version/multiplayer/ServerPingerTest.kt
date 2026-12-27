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
import com.movtery.zalithlauncher.utils.network.ServerAddress
import io.ktor.utils.io.core.writeFully
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

private const val TIMEOUT_MILLIS = 5_000L

/** 监听本地端口的假 Minecraft 服务器，第 index 个连接交给 handler 处理 */
private class FakeServer(private val handler: (index: Int, socket: Socket) -> Unit) : Closeable {
    private val serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    /** handler 抛出的第一个异常 */
    private val failure = AtomicReference<Throwable?>()

    private val thread = thread(isDaemon = true, name = "fake-minecraft-server") {
        var index = 0
        while (true) {
            val socket = try {
                serverSocket.accept()
            } catch (e: SocketException) {
                //服务器套接字已关闭
                break
            }
            try {
                socket.use {
                    it.soTimeout = TIMEOUT_MILLIS.toInt()
                    handler(index++, it)
                }
            } catch (e: Throwable) {
                failure.compareAndSet(null, e)
            }
        }
    }

    val port: Int get() = serverSocket.localPort

    fun resolved(original: ServerAddress = ServerAddress.parse("127.0.0.1:$port")): ResolvedServerAddress {
        return ResolvedServerAddress(
            hostName = "127.0.0.1",
            hostIp = "127.0.0.1",
            port = port,
            address = InetSocketAddress("127.0.0.1", port),
            original = original
        )
    }

    /** handler 在后台线程里运行，其中的断言失败不会直接让测试失败，这里把它抛回测试线程 */
    fun rethrowFailure() {
        failure.get()?.let { throw AssertionError("Fake server handler failed", it) }
    }

    override fun close() {
        serverSocket.close()
        thread.join(TIMEOUT_MILLIS)
    }
}

/** 握手包的内容 */
private class Handshake(val protocol: Int, val host: String, val port: Int, val intent: Int)

/** 一次完整的状态协议交互中，从启动器读到的内容 */
private class StatusExchange(val handshake: Handshake, val ping: ByteArray)

/** 旧协议 ping 请求的内容 */
private class LegacyRequest(val channel: String, val host: String, val port: Int)

private fun InputStream.readVarIntValue(): Int {
    var numRead = 0
    var result = 0
    var read: Int
    do {
        read = read()
        check(read != -1) { "Unexpected end of stream" }
        result = result or ((read and 0x7F) shl (7 * numRead))
        numRead++
        check(numRead <= 5) { "VarInt too big" }
    } while (read and 0x80 != 0)
    return result
}

private fun InputStream.readExactly(count: Int): ByteArray {
    val bytes = ByteArray(count)
    var offset = 0
    while (offset < count) {
        val read = read(bytes, offset, count - offset)
        check(read > 0) { "Unexpected end of stream" }
        offset += read
    }
    return bytes
}

/** 读一帧数据包 */
private fun InputStream.readFrame(): ByteArray = readExactly(readVarIntValue())

private fun InputStream.readMcString(): String = String(readExactly(readVarIntValue()), Charsets.UTF_8)

/** 读握手包与状态请求，返回握手内容 */
private fun InputStream.readHandshake(): Handshake {
    val handshake = DataInputStream(ByteArrayInputStream(readFrame()))
    assertEquals(0, handshake.readVarIntValue())
    val result = Handshake(
        protocol = handshake.readVarIntValue(),
        host = handshake.readMcString(),
        port = handshake.readUnsignedShort(),
        intent = handshake.readVarIntValue()
    )
    assertEquals(0, handshake.available())
    //状态请求包的内容只有包 id
    assertArrayEquals(byteArrayOf(0), readFrame())
    return result
}

private fun DataInputStream.readLegacyString(): String {
    val bytes = ByteArray(readUnsignedShort() * 2)
    readFully(bytes)
    return String(bytes, StandardCharsets.UTF_16BE)
}

/** 把数据包内容包进一帧 */
private fun frame(vararg content: ByteArray): ByteArray = buildPacket {
    val body = packet(*content)
    writeVarInt(body.size)
    writeFully(body)
}

private fun packet(vararg content: ByteArray): ByteArray = buildPacket {
    content.forEach { writeFully(it) }
}

private fun varInt(value: Int): ByteArray = buildPacket { writeVarInt(value) }

private fun string(value: String): ByteArray = buildPacket { writeMCString(value) }

private fun respond(socket: Socket, body: ByteArray) {
    val output = socket.getOutputStream()
    output.write(frame(body))
    output.flush()
}

/** 读取握手包与状态请求并回应状态，随后读出启动器发来的 ping 包 */
private fun exchangeStatus(socket: Socket, json: String): StatusExchange {
    val input = socket.getInputStream()
    val handshake = input.readHandshake()
    respond(socket, packet(byteArrayOf(0x00), string(json)))
    return StatusExchange(handshake, input.readFrame())
}

/** 读出旧协议 ping 的请求，并以断线包回应 */
private fun handleLegacy(socket: Socket, response: String): LegacyRequest {
    val data = DataInputStream(BufferedInputStream(socket.getInputStream()))
    assertEquals(0xFE, data.readUnsignedByte())
    assertEquals(0x01, data.readUnsignedByte())
    assertEquals(0xFA, data.readUnsignedByte())
    val channel = data.readLegacyString()
    val payload = ByteArray(data.readUnsignedShort())
    data.readFully(payload)
    val payloadData = DataInputStream(ByteArrayInputStream(payload))
    assertEquals(127, payloadData.readUnsignedByte())
    val request = LegacyRequest(channel, payloadData.readLegacyString(), payloadData.readInt())

    val output = DataOutputStream(socket.getOutputStream())
    output.writeByte(0xFF)
    output.writeShort(response.length)
    output.write(response.toByteArray(StandardCharsets.UTF_16BE))
    output.flush()
    return request
}

/**
 * 断言状态协议的 ping 以指定类型的异常失败
 * handler 负责写出畸形的回应：afterStatus 为 false 时在读完握手包与状态请求后调用，为 true 时在正常完成状态响应后调用。
 * 读完启动器发来的数据再关闭连接，否则对端收到的会是连接重置而不是正常的流结束
 */
private fun assertStatusPingFails(
    expected: Class<out Throwable>,
    afterStatus: Boolean = false,
    handler: (Socket) -> Unit
) {
    FakeServer { index, socket ->
        if (index == 0) {
            if (afterStatus) exchangeStatus(socket, "{}") else socket.getInputStream().readHandshake()
            handler(socket)
        }
    }.use { server ->
        assertThrows(expected) {
            runBlocking { pingServer(server.resolved(), timeoutMillis = TIMEOUT_MILLIS) }
        }
        server.rethrowFailure()
    }
}

class ServerPingerTest {

    @Test
    fun `status ping succeeds with the vanilla handshake`() {
        val json = """{"description":"§aHello","players":{"max":20,"online":3},"version":{"name":"1.21","protocol":767}}"""
        val exchange = AtomicReference<StatusExchange>()
        FakeServer { _, socket ->
            val result = exchangeStatus(socket, json)
            //把 ping 包原样作为 pong 回应
            respond(socket, result.ping)
            exchange.set(result)
        }.use { server ->
            val result = runBlocking { pingServer(server.resolved(), timeoutMillis = TIMEOUT_MILLIS) }
            server.rethrowFailure()

            val handshake = exchange.get().handshake
            assertEquals(779, handshake.protocol)
            assertEquals("127.0.0.1", handshake.host)
            assertEquals(server.port, handshake.port)
            assertEquals(1, handshake.intent)
            //ping 包为包 id 加 8 字节的时间戳
            val ping = exchange.get().ping
            assertArrayEquals(byteArrayOf(0x01), ping.copyOf(1))
            assertEquals(9, ping.size)

            assertNull(result.legacy)
            assertEquals("§aHello", (result.status.description as StringDescription).value)
            assertEquals(3, result.status.players?.online)
            assertEquals("1.21", result.status.version?.name)
            assertTrue((result.pingMs ?: -1L) >= 0L)
        }
    }

    @Test
    fun `pong payload is not required to match the ping`() {
        FakeServer { _, socket ->
            exchangeStatus(socket, "{}")
            respond(socket, packet(byteArrayOf(0x01), ByteArray(7) + byteArrayOf(42)))
        }.use { server ->
            val result = runBlocking { pingServer(server.resolved(), timeoutMillis = TIMEOUT_MILLIS) }
            server.rethrowFailure()

            assertNull(result.legacy)
        }
    }

    @Test
    fun `redirected address is reported in the handshake host`() {
        val exchange = AtomicReference<StatusExchange>()
        FakeServer { _, socket ->
            val result = exchangeStatus(socket, "{}")
            respond(socket, result.ping)
            exchange.set(result)
        }.use { server ->
            //地址经 SRV 重定向到了当前地址
            val resolved = server.resolved(original = ServerAddress.parse("mc.example.com"))
            runBlocking { pingServer(resolved, timeoutMillis = TIMEOUT_MILLIS) }
            server.rethrowFailure()

            assertEquals("127.0.0.1?_o=mc.example.com%3A25565", exchange.get().handshake.host)
            assertEquals(server.port, exchange.get().handshake.port)
        }
    }

    @Test
    fun `handshake host keeps the original address when not redirected`() {
        val original = ServerAddress.parse("mc.example.com")
        val resolved = ResolvedServerAddress(
            hostName = "mc.example.com",
            hostIp = "1.2.3.4",
            port = original.port,
            address = InetSocketAddress("1.2.3.4", original.port),
            original = original
        )

        assertEquals("mc.example.com", handshakeHost(resolved))
    }

    @Test
    fun `negative string length fails`() {
        assertStatusPingFails(IllegalArgumentException::class.java) { socket ->
            respond(socket, packet(byteArrayOf(0x00), varInt(-1)))
        }
    }

    @Test
    fun `oversized string length fails`() {
        assertStatusPingFails(IllegalArgumentException::class.java) { socket ->
            respond(socket, packet(byteArrayOf(0x00), varInt(Int.MAX_VALUE)))
        }
    }

    @Test
    fun `string longer than the frame fails`() {
        assertStatusPingFails(IllegalArgumentException::class.java) { socket ->
            respond(socket, packet(byteArrayOf(0x00), varInt(100)))
        }
    }

    @Test
    fun `string longer than the max chars fails`() {
        //字节数未超上限，解码后的字符数超限；直接按长度前缀编码，不经过写入端对长度的检查
        val json = """{"description":"${"a".repeat(40000)}"}""".toByteArray()
        assertStatusPingFails(IllegalArgumentException::class.java) { socket ->
            respond(socket, packet(byteArrayOf(0x00), varInt(json.size), json))
        }
    }

    @Test
    fun `zero frame length fails`() {
        assertStatusPingFails(IllegalStateException::class.java) { socket ->
            socket.getOutputStream().let {
                it.write(byteArrayOf(0x00))
                it.flush()
            }
        }
    }

    @Test
    fun `frame length wider than 21 bits fails`() {
        assertStatusPingFails(IllegalStateException::class.java) { socket ->
            socket.getOutputStream().let {
                it.write(byteArrayOf(0x80.toByte(), 0x80.toByte(), 0x80.toByte(), 0x00))
                it.flush()
            }
        }
    }

    @Test
    fun `truncated frame fails`() {
        assertStatusPingFails(IOException::class.java) { socket ->
            //帧头声明 200 字节，实际只发出一部分就断开
            val body = packet(byteArrayOf(0x00), varInt(190)) + ByteArray(50) { 0x61 }
            socket.getOutputStream().let {
                it.write(varInt(200) + body)
                it.flush()
            }
        }
    }

    @Test
    fun `trailing bytes in the frame fail`() {
        assertStatusPingFails(IllegalStateException::class.java) { socket ->
            respond(socket, packet(byteArrayOf(0x00), string("{}"), byteArrayOf(0x00)))
        }
    }

    @Test
    fun `unknown packet id fails`() {
        assertStatusPingFails(IllegalArgumentException::class.java) { socket ->
            respond(socket, packet(byteArrayOf(0x02)))
        }
    }

    @Test
    fun `pong longer than expected fails`() {
        assertStatusPingFails(IllegalStateException::class.java, afterStatus = true) { socket ->
            respond(socket, packet(byteArrayOf(0x01), ByteArray(8), byteArrayOf(0x00)))
        }
    }

    @Test
    fun `pong shorter than a long fails`() {
        assertStatusPingFails(IllegalArgumentException::class.java, afterStatus = true) { socket ->
            respond(socket, packet(byteArrayOf(0x01), ByteArray(4)))
        }
    }

    @Test
    fun `pong with a wrong packet id fails`() {
        assertStatusPingFails(IllegalArgumentException::class.java, afterStatus = true) { socket ->
            respond(socket, packet(byteArrayOf(0x00), ByteArray(8)))
        }
    }

    @Test
    fun `falls back to the legacy ping when the status ping fails`() {
        val request = AtomicReference<LegacyRequest>()
        //1.4 到 1.6 的回应格式：§1、协议版本、游戏版本、MOTD、在线人数、人数上限
        val response = listOf("§1", "61", "1.6.4", "Legacy MOTD", "12", "20").joinToString("\u0000")
        FakeServer { index, socket ->
            if (index == 0) {
                //第一个连接读出状态协议的请求后不回应，直接断开
                socket.getInputStream().readHandshake()
            } else {
                request.set(handleLegacy(socket, response))
            }
        }.use { server ->
            val result = runBlocking { pingServer(server.resolved(), timeoutMillis = TIMEOUT_MILLIS) }
            server.rethrowFailure()

            val legacy = result.legacy
            assertEquals("1.6.4", legacy?.gameVersion)
            assertEquals(61, legacy?.protocolVersion)
            assertEquals("Legacy MOTD", legacy?.motd)
            assertEquals(12, legacy?.online)
            assertEquals(20, legacy?.max)
            //旧协议无法测量延迟
            assertNull(result.pingMs)
            assertEquals("Legacy MOTD", (result.status.description as StringDescription).value)
            assertEquals(20, result.status.players?.max)
            assertEquals("1.6.4", result.status.version?.name)

            assertEquals("MC|PingHost", request.get().channel)
            assertEquals("127.0.0.1", request.get().host)
            assertEquals(server.port, request.get().port)
        }
    }

    @Test
    fun `legacy response without the marker is ignored`() {
        //1.4 以前的回应格式：MOTD、在线人数、人数上限
        val response = listOf("Legacy MOTD", "12", "20").joinToString("\u0000")
        FakeServer { index, socket ->
            if (index == 0) {
                socket.getInputStream().readHandshake()
            } else {
                handleLegacy(socket, response)
            }
        }.use { server ->
            //状态协议的失败原因原样抛出
            assertThrows(IOException::class.java) {
                runBlocking { pingServer(server.resolved(), timeoutMillis = TIMEOUT_MILLIS) }
            }
            server.rethrowFailure()
        }
    }
}
