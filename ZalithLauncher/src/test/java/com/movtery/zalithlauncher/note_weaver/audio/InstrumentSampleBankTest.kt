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

package com.movtery.zalithlauncher.note_weaver.audio

import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNotSame
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertSame
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** 音源缓存测试：命中不重解码、超上限按最久未用驱逐、失败不缓存、不同音源不冲突 */
class InstrumentSampleBankTest {

    private fun sound(instrument: Int) =
        InstrumentSound(instrument, "key$instrument", "36", File("fake$instrument"))

    private fun bank(
        maxCacheBytes: Long = 1024 * 1024,
        decodeCount: AtomicInteger = AtomicInteger(0),
        framesPerSample: Int = 16
    ): InstrumentSampleBank {
        return InstrumentSampleBank(
            maxCacheBytes = maxCacheBytes,
            decoder = {
                decodeCount.incrementAndGet()
                DecodedSample(FloatArray(framesPerSample) { 0.5f }, 48_000)
            }
        )
    }

    @Test
    fun `cached sample is not decoded twice`() {
        val decodeCount = AtomicInteger(0)
        val bank = bank(decodeCount = decodeCount)

        val first = bank.getSample(sound(0))
        val second = bank.getSample(sound(0))

        assertEquals(1, decodeCount.get())
        assertSame(first, second)
    }

    @Test
    fun `least recently used sample is evicted over capacity`() {
        val decodeCount = AtomicInteger(0)
        // 上限 100B，每个样本 16 帧 × 4B = 64B：装第二个时驱逐最久未用的第一个
        val bank = bank(maxCacheBytes = 100, decodeCount = decodeCount)

        val first = bank.getSample(sound(0))
        bank.getSample(sound(1))
        val reloaded = bank.getSample(sound(0))

        assertEquals(3, decodeCount.get())
        assertNotSame(first, reloaded)
    }

    @Test
    fun `decode failure is not cached`() {
        val decodeCount = AtomicInteger(0)
        val bank = InstrumentSampleBank(
            decoder = {
                decodeCount.incrementAndGet()
                null
            }
        )

        assertNull(bank.getSample(sound(0)))
        assertNull(bank.getSample(sound(0)))

        assertEquals(2, decodeCount.get()) // 失败结果不缓存，每次重试解码
    }

    @Test
    fun `same instrument id with different sound files does not collide`() {
        // 自定义乐器 ID 仅谱面内有效：A 谱面的 16 号与 B 谱面的 16 号是不同音源，不能共用缓存
        val bank = InstrumentSampleBank(
            decoder = { file -> DecodedSample(FloatArray(4) { file.name.hashCode().toFloat() }, 48_000) }
        )
        val songA = InstrumentSound(16, "key", "36", File("fakeA/orb.ogg"))
        val songB = InstrumentSound(16, "key", "36", File("fakeB/firework.ogg"))

        val sampleA = bank.getSample(songA)
        val sampleB = bank.getSample(songB)
        val sampleAAgain = bank.getSample(songA)

        assertNotSame(sampleA, sampleB)
        assertSame(sampleA, sampleAAgain)
    }
}
