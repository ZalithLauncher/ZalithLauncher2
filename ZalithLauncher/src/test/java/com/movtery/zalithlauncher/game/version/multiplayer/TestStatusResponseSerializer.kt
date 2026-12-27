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

import com.movtery.zalithlauncher.game.version.multiplayer.description.ComponentDescription
import com.movtery.zalithlauncher.game.version.multiplayer.description.ComponentDescriptionRoot
import com.movtery.zalithlauncher.game.version.multiplayer.description.ServerDescription
import com.movtery.zalithlauncher.game.version.multiplayer.description.StringDescription
import java.nio.ByteBuffer
import java.util.*
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class TestStatusResponseSerializer {

    @Test
    fun testSerializer1() {
        val element = buildJsonArray {
            addJsonObject {
                put("text", JsonPrimitive("123"))
            }
            addJsonObject {
                put("type", JsonPrimitive("text"))
                put("text", JsonPrimitive("abc"))
                put("color", JsonPrimitive("yellow"))
                put("extra", buildJsonArray {
                    addJsonObject {
                        put("text", JsonPrimitive("def"))
                        put("color", JsonPrimitive("red"))
                    }
                })
            }
            addJsonObject {
                put("text", JsonPrimitive("123"))
            }
            addJsonObject {
                put("text", JsonPrimitive("456"))
                put("color", JsonPrimitive("blue"))
            }
            addJsonObject {
                put("text", JsonPrimitive("789"))
            }
        }

        println("")
        println(element)
        val data = parseDescriptionFromJson(element)

        println("======================")

        println(data)
        println("")
    }

    @Test
    fun testSerializer2() {
        val element = buildJsonArray {
            add(JsonPrimitive("123"))
            addJsonObject {
                put("text", JsonPrimitive("123"))
                put("color", JsonPrimitive("red"))
                put("extra", buildJsonArray {
                    add(JsonPrimitive("456"))
                })
            }
            add(JsonPrimitive("abc"))
        }

        println("")
        println(element)
        val data = parseDescriptionFromJson(element)

        println("======================")

        println(data)
        println("")
    }

    @Test
    fun `status response with players and version parses`() {
        val status = StatusResponse.parse(
            """{"description":{"text":"Hi"},"players":{"max":20,"online":1},"version":{"name":"1.21","protocol":767}}"""
        )

        assertEquals(20, status.players?.max)
        assertEquals(1, status.players?.online)
        assertEquals("1.21", status.version?.name)
        assertEquals(767, status.version?.protocol)
        assertEquals("Hi", status.description.flattenText())
    }

    @Test
    fun `missing players and version are treated as absent`() {
        val status = StatusResponse.parse("""{"description":"Hi"}""")

        assertNull(status.players)
        assertNull(status.version)
    }

    @Test
    fun `malformed players and version are treated as absent`() {
        //players 的类型不符，version 缺少 protocol
        val status = StatusResponse.parse("""{"players":"oops","version":{"name":"1.21"}}""")

        assertNull(status.players)
        assertNull(status.version)
    }

    @Test
    fun `root that is not an object fails`() {
        assertThrows(SerializationException::class.java) { StatusResponse.parse("[1, 2]") }
        assertThrows(SerializationException::class.java) { StatusResponse.parse("\"text\"") }
    }

    @Test
    fun `invalid json fails`() {
        assertThrows(SerializationException::class.java) { StatusResponse.parse("not json") }
    }

    @Test
    fun `lenient json parses`() {
        //键未加引号
        val status = StatusResponse.parse(
            """{description:"Hi", players:{max:20, online:1}, version:{name:"1.21", protocol:767}}"""
        )

        assertEquals(20, status.players?.max)
    }

    @Test
    fun `description nested deeper than the limit is cut with an ellipsis`() {
        //由内向外逐层嵌套，最外层的深度为 0
        var element: JsonObject = buildJsonObject { put("text", "17") }
        for (depth in 16 downTo 0) {
            val child = element
            element = buildJsonObject {
                put("text", depth.toString())
                put("extra", buildJsonArray { add(child) })
            }
        }

        val description = StatusResponse.parse(buildJsonObject { put("description", element) }.toString()).description

        //深度 0 到 16 的组件保留，其后的组件以省略号代替
        assertEquals((0..16).joinToString("") + "...", description.flattenText())
    }

    @Test
    fun `valid favicon parses`() {
        assertNotNull(statusWithFavicon(pngHeader(64, 64)).favicon)
        //上限尺寸
        assertNotNull(statusWithFavicon(pngHeader(1024, 1024)).favicon)
        //base64 中夹带的换行会被剔除
        assertNotNull(statusWithFavicon(pngHeader(64, 64), lineWrapped = true).favicon)
    }

    @Test
    fun `invalid favicons are dropped`() {
        //不是 PNG
        assertNull(statusWithFavicon("not a png".toByteArray()).favicon)
        //宽高超出上限
        assertNull(statusWithFavicon(pngHeader(1025, 64)).favicon)
        //位深、颜色类型不合法
        assertNull(statusWithFavicon(pngHeader(64, 64, bitDepth = 3)).favicon)
        assertNull(statusWithFavicon(pngHeader(64, 64, colorType = 5)).favicon)
        //签名不符
        assertNull(statusWithFavicon(pngHeader(64, 64, signature = 0L)).favicon)
        //base64 中混有换行以外的非法字符
        assertNull(statusWithFavicon(pngHeader(64, 64), corrupted = true).favicon)
        //前缀不符
        assertNull(StatusResponse.parse("""{"favicon":"data:image/jpeg;base64,AAAA"}""").favicon)
    }

    private fun statusWithFavicon(
        icon: ByteArray,
        lineWrapped: Boolean = false,
        corrupted: Boolean = false
    ): StatusResponse {
        val base64 = Base64.getEncoder().encodeToString(icon)
        val data = when {
            lineWrapped -> base64.chunked(76).joinToString("\n")
            corrupted -> base64.replaceRange(2, 2, " ")
            else -> base64
        }
        return StatusResponse.parse("""{"favicon":"data:image/png;base64,$data"}""")
    }

    /** 合法 PNG 的文件头：签名与 13 字节的 IHDR 数据 */
    private fun pngHeader(
        width: Int,
        height: Int,
        bitDepth: Int = 8,
        colorType: Int = 6,
        signature: Long = 0x89504E470D0A1A0AUL.toLong()
    ): ByteArray = ByteBuffer.allocate(33)
        .putLong(signature)
        .putInt(13)
        .putInt(0x49484452)
        .putInt(width)
        .putInt(height)
        .put(bitDepth.toByte())
        .put(colorType.toByte())
        //压缩方法、滤波方法、隔行方法
        .put(0)
        .put(0)
        .put(0)
        //CRC
        .putInt(0)
        .array()

    private fun ServerDescription?.flattenText(): String = when (this) {
        is ComponentDescriptionRoot -> values.joinToString("") { it.flattenText() }
        is ComponentDescription -> text + extra.joinToString("") { it.flattenText() }
        is StringDescription -> value
        else -> ""
    }
}