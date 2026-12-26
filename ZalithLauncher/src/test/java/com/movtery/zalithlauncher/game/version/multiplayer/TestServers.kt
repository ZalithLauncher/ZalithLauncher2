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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.TimeoutException

class TestServers {

    @Test
    fun testSingleServerData() {
        val ip = "cn.mccisland.net"
        val address = ServerAddress.parse(ip)

        runBlocking {
            launch {
                runCatching {
                    val resolvedAddress = address.resolve()
                    val result = pingServer(resolvedAddress)
                    println("ip = $ip, Ping = ${result.pingMs}, status = ${result.status}")
                }.onFailure {
                    if (it is CancellationException) throw it
                    it.printStackTrace()
                }
            }
        }
    }

    @Test(expected = TimeoutException::class)
    fun testPingTimeoutIsNotCancellation() {
        ServerSocket(0).use { server ->
            val resolved = ResolvedServerAddress(
                hostName = "localhost",
                hostIp = "127.0.0.1",
                port = server.localPort,
                address = InetSocketAddress("127.0.0.1", server.localPort),
                original = ServerAddress("localhost", server.localPort)
            )

            runBlocking {
                pingServer(resolved, timeoutMillis = 100)
            }
        }
    }

    @Test(expected = TimeoutCancellationException::class)
    fun testParentTimeoutRemainsCancellation() {
        ServerSocket(0).use { server ->
            val resolved = ResolvedServerAddress(
                hostName = "localhost",
                hostIp = "127.0.0.1",
                port = server.localPort,
                address = InetSocketAddress("127.0.0.1", server.localPort),
                original = ServerAddress("localhost", server.localPort)
            )

            runBlocking {
                withTimeout(100) {
                    pingServer(resolved, timeoutMillis = 5000)
                }
            }
        }
    }
}