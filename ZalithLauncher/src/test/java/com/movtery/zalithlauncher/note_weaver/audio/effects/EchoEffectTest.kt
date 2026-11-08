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

package com.movtery.zalithlauncher.note_weaver.audio.effects

import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import org.junit.Test
import kotlin.math.sqrt
import kotlin.random.Random

/** 反馈延迟回声：重复时点、衰减几何、稳定性与参数热切换 */
class EchoEffectTest {

    private val rate = 48_000

    @Test
    fun `impulse repeats at delay intervals with feedback decay`() {
        val effect = EchoEffect(rate)
        // 10ms @ 48kHz = 480 帧；wet=1 时输出 = 干声 + 延迟线
        effect.apply(EchoConfig(enabled = true, delayMs = 10f, feedback = 0.5f, wet = 1f))
        val bufL = FloatArray(rate).also { it[0] = 1f }
        val bufR = FloatArray(rate)
        effect.process(bufL, bufR, rate)

        assertEquals("干声直通", 1f, bufL[0], 1e-6f)
        assertEquals("第一次回声", 1f, bufL[480], 1e-5f)
        assertEquals("第二次回声 = ×feedback", 0.5f, bufL[960], 1e-4f)
        assertEquals("第三次回声", 0.25f, bufL[1440], 1e-3f)
        assertEquals("回声不应提前", 0f, bufL[479], 1e-6f)
        assertEquals("回声不应拖尾错位", 0f, bufL[481], 1e-6f)
    }

    @Test
    fun `high feedback tail converges to silence`() {
        val effect = EchoEffect(rate)
        effect.apply(EchoConfig(enabled = true, delayMs = 100f, feedback = 0.9f, wet = 1f))
        val random = Random(7)
        val bufL = FloatArray(rate * 6)
        val bufR = FloatArray(rate * 6)
        for (i in 0 until rate) bufL[i] = random.nextFloat() * 2f - 1f // 1s 噪声 + 5s 静默
        effect.process(bufL, bufR, bufL.size)

        for (v in bufL) assertTrue(v.isFinite())
        val tail = bufL.copyOfRange(rate * 5, rate * 6)
        // 高反馈梳状对噪声有谐振增益（≈1/(1-fb²)），收敛判断放宽到 −20dB 以下
        assertTrue("尾音未收敛 rms=${rms(tail)}", rms(tail) < 0.05)
    }

    @Test
    fun `delay change preserves tail through crossfade`() {
        val effect = EchoEffect(rate)
        effect.apply(EchoConfig(enabled = true, delayMs = 10f, feedback = 0.5f, wet = 1f))
        val bufL = FloatArray(1_000).also { it[0] = 1f }
        val bufR = FloatArray(1_000)
        effect.process(bufL, bufR, bufL.size)

        effect.apply(EchoConfig(enabled = true, delayMs = 15f, feedback = 0.5f, wet = 1f))
        bufL.fill(0f)
        bufR.fill(0f)
        effect.process(bufL, bufR, bufL.size)
        assertTrue("延迟变化不应直接清空已有尾音", rms(bufL) > 1e-6)
        for (v in bufL) assertTrue(v.isFinite())
    }

    @Test
    fun `reset clears tail`() {
        val effect = EchoEffect(rate)
        effect.apply(EchoConfig(enabled = true, delayMs = 10f, feedback = 0.9f, wet = 1f))
        val bufL = FloatArray(1_000).also { it[0] = 1f }
        val bufR = FloatArray(1_000)
        effect.process(bufL, bufR, bufL.size)

        effect.reset()
        bufL.fill(0f)
        bufR.fill(0f)
        effect.process(bufL, bufR, bufL.size)
        assertEquals(0.0, rms(bufL), 1e-9)
    }

    private fun rms(samples: FloatArray): Double =
        sqrt(samples.fold(0.0) { acc, v -> acc + v.toDouble() * v } / samples.size)
}
