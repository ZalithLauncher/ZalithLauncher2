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

package com.movtery.zalithlauncher.note_weaver.format

import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import junit.framework.TestCase.fail
import org.junit.Test
import java.io.ByteArrayOutputStream

class NbsParserTest {

    @Test
    fun `old format without version marker`() {
        val b = NbsBytesBuilder()
        b.i16(100) // 旧格式：首 short 为长度且非 0，无版本号；头部长度字段被忽略（以音符推导）
        headerTail(b, layerCount = 2, tempo = 400)
        // 自定义槽位归一化：旧格式首槽位默认 10，instrument 10 归一化为 16；instrument 5 不变
        // 同一 tick 的两个音符：tick 跳步只写一次，层间用层跳步衔接
        b.i16(1) // tick 0
        b.i16(1) // layer 0
        b.u8(5); b.u8(45)
        b.i16(1) // layer 1
        b.u8(10); b.u8(33)
        endNotes(b)
        footer(b, version = 0, layerCount = 2)

        val song = NbsParser.parse(b.toBytes())

        assertEquals(0, song.version)
        assertEquals(1, song.lengthTicks) // 有效长度 = 最后音符 tick(0) + 1，头部声明的 100 被忽略
        assertEquals(4f, song.tempo)
        assertEquals(2, song.layerCount)
        assertEquals("title", song.title)
        assertEquals(setOf(NbsInstrument.GUITAR), song.usedInstruments)
        assertEquals(setOf(0), song.usedCustomInstrumentIndices)
        val layer1 = song.layers[1]!!
        assertEquals(16, layer1.notes[0]!!.instrument)
        assertEquals(100, layer1.volume)
        assertEquals(100, layer1.panning) // v2 之前无层声像
    }

    @Test
    fun `new format v1 derives length from last note tick`() {
        val b = NbsBytesBuilder()
        b.i16(0) // 新格式标记
        b.u8(1) // version
        b.u8(10) // 自定义乐器起始槽位
        headerTail(b, layerCount = 1)
        note(b, tickJump = 4, layerJump = 1, inst = 0, key = 45, version = 1) // tick 3, layer 0
        endNotes(b)
        footer(b, version = 1, layerCount = 1)

        val song = NbsParser.parse(b.toBytes())

        assertEquals(1, song.version)
        assertEquals(4, song.lengthTicks) // 最后音符 tick(3) + 1
        assertEquals(45, song.layers[0]!!.notes[3]!!.key)
    }

    @Test
    fun `v3 ignores header length and derives from last note tick`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(3)
        b.u8(10)
        b.i16(50) // v3+ 头部长度字段：NBS 读取时忽略，以最后音符为准
        headerTail(b, layerCount = 1)
        note(b, tickJump = 2, layerJump = 1, inst = 3, key = 40, version = 3)
        endNotes(b)
        footer(b, version = 3, layerCount = 1)

        val song = NbsParser.parse(b.toBytes())

        assertEquals(3, song.version)
        assertEquals(2, song.lengthTicks) // 最后音符 tick(1) + 1，头部声明的 50 被忽略
        assertFalse(song.loop)
        assertEquals(3, song.layers[0]!!.notes[1]!!.instrument)
        assertEquals(100, song.layers[0]!!.notes[1]!!.velocity)
    }

    @Test
    fun `v4 loop fields and extended note fields`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(4)
        b.u8(16)
        b.i16(60)
        headerTail(b, layerCount = 1)
        b.u8(1) // loop 开
        b.u8(0) // 无限循环
        b.i16(10) // loop 起点 tick
        note(b, tickJump = 1, layerJump = 1, inst = 2, key = 38, version = 4, velocity = 80, panningStored = 50, pitch = -300)
        endNotes(b)
        footer(b, version = 4, layerCount = 1)

        val song = NbsParser.parse(b.toBytes())

        assertEquals(4, song.version)
        assertEquals(1, song.lengthTicks) // 最后音符 tick(0) + 1
        assertTrue(song.loop)
        assertEquals(0, song.maxLoopCount)
        assertEquals(10, song.loopStartTick)
        val note = song.layers[0]!!.notes[0]!!
        assertEquals(80, note.velocity)
        assertEquals(150, note.panning) // 格式内 0 为右声道：200 - 50 = 150
        assertEquals(-300, note.pitchCents)
    }

    @Test
    fun `v5 custom instruments are collected`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(5)
        b.u8(16)
        b.i16(10)
        headerTail(b, layerCount = 1)
        b.u8(0); b.u8(0); b.i16(0) // 无循环
        note(b, tickJump = 1, layerJump = 1, inst = 16, key = 45, version = 5)
        endNotes(b)
        footer(b, version = 5, layerCount = 1, customCount = 2)
        b.str("Sine"); b.str("sine/sine1.ogg"); b.u8(45); b.u8(1)
        b.str("Bell2"); b.str("custom/bell2.ogg"); b.u8(50); b.u8(0)

        val song = NbsParser.parse(b.toBytes())

        assertEquals(5, song.version)
        assertEquals(2, song.customInstruments.size)
        assertEquals("sine/sine1.ogg", song.customInstruments[0].file)
        assertEquals(50, song.customInstruments[1].key)
        assertEquals(setOf(0), song.usedCustomInstrumentIndices)
        assertTrue(song.usedInstruments.isEmpty())
    }

    @Test
    fun `carriage return in strings becomes space`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(3)
        b.u8(10)
        b.i16(5)
        b.i16(1)
        b.str("A\rB")
        b.str("author"); b.str("orig"); b.str("desc")
        b.i16(500)
        b.u8(0); b.u8(30); b.u8(4)
        b.i32(0); b.i32(0); b.i32(0); b.i32(0); b.i32(0)
        b.str("m.mid")
        note(b, tickJump = 1, layerJump = 1, inst = 0, key = 45, version = 3)
        endNotes(b)
        footer(b, version = 3, layerCount = 1)

        assertEquals("A B", NbsParser.parse(b.toBytes()).title)
    }

    @Test
    fun `instrument ids are unsigned and out of range keys are clamped`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(5)
        b.u8(16)
        b.i16(10)
        headerTail(b, layerCount = 1)
        b.u8(0); b.u8(0); b.i16(0)
        note(b, tickJump = 1, layerJump = 1, inst = 143, key = 200, version = 5)
        endNotes(b)
        footer(b, version = 5, layerCount = 1, customCount = 128)
        repeat(128) { index ->
            b.str("Custom$index"); b.str(""); b.u8(45); b.u8(1)
        }

        val song = NbsParser.parse(b.toBytes())
        val note = song.layers[0]!!.notes[0]!!

        assertEquals(143, note.instrument)
        assertEquals(87, note.key)
        assertEquals(setOf(127), song.usedCustomInstrumentIndices)
    }

    @Test
    fun `custom instrument slots are normalized from a later first slot`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(5)
        b.u8(20)
        b.i16(10)
        headerTail(b, layerCount = 1)
        b.u8(0); b.u8(0); b.i16(0)
        note(b, tickJump = 1, layerJump = 1, inst = 20, key = 45, version = 5)
        endNotes(b)
        footer(b, version = 5, layerCount = 1, customCount = 1)
        b.str("Custom"); b.str(""); b.u8(45); b.u8(1)

        val song = NbsParser.parse(b.toBytes())

        assertEquals(16, song.layers[0]!!.notes[0]!!.instrument)
        assertEquals(setOf(0), song.usedCustomInstrumentIndices)
    }

    @Test
    fun `unsupported version throws format exception`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(6)
        b.u8(16)

        assertFormatFailure(b.toBytes())
    }

    @Test
    fun `negative note jumps throw format exception`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(3)
        b.u8(10)
        b.i16(5)
        headerTail(b, layerCount = 1)
        note(b, tickJump = -1, layerJump = 1, inst = 0, key = 45, version = 3)
        endNotes(b)
        footer(b, version = 3, layerCount = 1)

        assertFormatFailure(b.toBytes())
    }

    private fun assertFormatFailure(bytes: ByteArray) {
        try {
            NbsParser.parse(bytes)
            fail("expected NbsFormatException")
        } catch (_: NbsFormatException) {
            // 预期路径
        }
    }

    @Test
    fun `song metadata retains import source and represents empty optional fields as null`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(3)
        b.u8(10)
        b.i16(5)
        b.i16(1)
        b.str("Song name")
        b.str("") // author
        b.str("") // original author
        b.str("") // description
        b.i16(500)
        b.u8(0); b.u8(30); b.u8(4)
        b.i32(0); b.i32(0); b.i32(0); b.i32(0); b.i32(0)
        b.str("source.mid")
        note(b, tickJump = 1, layerJump = 1, inst = 0, key = 45, version = 3)
        endNotes(b)
        footer(b, version = 3, layerCount = 1)

        val song = NbsParser.parse(b.toBytes())

        assertEquals("Song name", song.title)
        assertEquals(null, song.author)
        assertEquals(null, song.originalAuthor)
        assertEquals(null, song.description)
        assertEquals("source.mid", song.importedFrom)
    }

    @Test
    fun `truncated file throws`() {
        val b = NbsBytesBuilder()
        b.i16(0)
        b.u8(4)
        b.u8(16)
        b.i16(60)
        headerTail(b, layerCount = 1)
        b.u8(1); b.u8(0); b.i16(10)
        val bytes = b.toBytes() // 音符段缺失即截断

        try {
            NbsParser.parse(bytes)
            fail("expected NbsFormatException")
        } catch (e: NbsFormatException) {
            // 预期路径
        }
    }

    /** 头部中版本探测字段之后、所有版本共用的部分 */
    private fun headerTail(b: NbsBytesBuilder, layerCount: Int, tempo: Int = 500) {
        b.i16(layerCount)
        b.str("title")
        b.str("author")
        b.str("orig")
        b.str("desc")
        b.i16(tempo)
        b.u8(0) // auto-save
        b.u8(30) // auto-save 时长
        b.u8(4) // 拍号
        b.i32(1) // 分钟数
        b.i32(0) // 左键
        b.i32(0) // 右键
        b.i32(0) // 添加方块
        b.i32(0) // 移除方块
        b.str("midi.mid")
    }

    private fun note(
        b: NbsBytesBuilder,
        tickJump: Int,
        layerJump: Int,
        inst: Int,
        key: Int,
        version: Int,
        velocity: Int = 100,
        panningStored: Int = 100,
        pitch: Int = 0
    ) {
        b.i16(tickJump)
        b.i16(layerJump)
        b.u8(inst)
        b.u8(key)
        if (version >= 4) {
            b.u8(velocity)
            b.u8(panningStored)
            b.i16(pitch)
        }
    }

    private fun endNotes(b: NbsBytesBuilder) {
        b.i16(0) // 层跳步循环结束
        b.i16(0) // tick 跳步循环结束
    }

    /** 层 footer 与自定义乐器段 */
    private fun footer(b: NbsBytesBuilder, version: Int, layerCount: Int, customCount: Int = 0) {
        repeat(layerCount) { i ->
            b.str("Layer$i")
            if (version >= 4) b.u8(0) // 锁定
            b.u8(100) // 音量
            if (version >= 2) b.u8(100) // 层声像（居中）
        }
        b.u8(customCount)
    }

    private class NbsBytesBuilder {
        private val out = ByteArrayOutputStream()

        fun u8(v: Int) {
            out.write(v and 0xFF)
        }

        fun i16(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
        }

        fun i32(v: Int) {
            out.write(v and 0xFF)
            out.write((v shr 8) and 0xFF)
            out.write((v shr 16) and 0xFF)
            out.write((v shr 24) and 0xFF)
        }

        fun str(s: String) {
            val bytes = s.toByteArray(Charsets.ISO_8859_1)
            i32(bytes.size)
            out.write(bytes)
        }

        fun toBytes(): ByteArray = out.toByteArray()
    }
}
