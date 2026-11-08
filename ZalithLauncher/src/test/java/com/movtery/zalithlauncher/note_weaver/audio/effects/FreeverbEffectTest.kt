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
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Freeverb 混响：尾音存在性与衰减、干声直通、参数扫描稳定性 */
class FreeverbEffectTest {

    private val rate = 48_000

    @Test
    fun `noise burst produces decaying tail beyond one second`() {
        val effect = FreeverbEffect(rate)
        effect.apply(ReverbConfig(enabled = true, roomSize = 1f, damping = 0.2f, wet = 1f))
        val random = Random(11)
        val bufL = FloatArray(rate * 3)
        val bufR = FloatArray(rate * 3)
        // 0.5s 噪声 + 2.5s 静默，观察干声结束后的混响尾
        for (i in 0 until rate / 2) bufL[i] = random.nextFloat() * 2f - 1f
        effect.process(bufL, bufR, bufL.size)

        for (v in bufL) assertTrue(v.isFinite())
        val early = bufL.copyOfRange(rate, rate * 3 / 2)
        val late = bufL.copyOfRange(rate * 2, rate * 5 / 2)
        val earlyRms = rms(early)
        val lateRms = rms(late)
        assertTrue("尾音能量过低 early=$earlyRms", earlyRms > 0.005)
        assertTrue("尾音应衰减 late=$lateRms > early=$earlyRms", lateRms < earlyRms)
        assertTrue("3 秒后应接近耗尽 late=$lateRms", lateRms < 0.05)
    }

    @Test
    fun `dry signal passes through untouched before first reflection`() {
        val effect = FreeverbEffect(rate)
        effect.apply(ReverbConfig(enabled = true, roomSize = 0.9f, damping = 0f, wet = 1f))
        val random = Random(11)
        val bufL = FloatArray(2_400) { random.nextFloat() * 2f - 1f }
        val bufR = FloatArray(2_400) { random.nextFloat() * 2f - 1f }
        val dryL = bufL.copyOf()
        // 最短梳状延迟（~25ms = 1214 帧）之前湿声为零，干声段应保持原样
        effect.process(bufL, bufR, bufL.size)
        for (i in 0 until 1_000) {
            assertEquals("干声被改动 idx=$i", dryL[i], bufL[i], 1e-6f)
        }
    }

    @Test
    fun `silence stays silent`() {
        val effect = FreeverbEffect(rate)
        effect.apply(ReverbConfig(enabled = true, roomSize = 1f, damping = 0f, wet = 1f))
        val bufL = FloatArray(rate)
        val bufR = FloatArray(rate)
        effect.process(bufL, bufR, rate)
        assertEquals(0.0, rms(bufL), 1e-9)
    }

    @Test
    fun `parameter sweep stays finite and bounded`() {
        val random = Random(3)
        val input = FloatArray(rate) { random.nextFloat() * 2f - 1f }
        for (room in 0..4) {
            for (damp in 0..4) {
                val effect = FreeverbEffect(rate)
                effect.apply(
                    ReverbConfig(
                        enabled = true,
                        roomSize = room / 4f,
                        damping = damp / 4f,
                        wet = 1f
                    )
                )
                val bufL = input.copyOf()
                val bufR = FloatArray(input.size)
                effect.process(bufL, bufR, input.size)
                for (v in bufL) assertTrue("room=$room damp=$damp 出现非有限值", v.isFinite())
                val peak = bufL.maxOf { abs(it) }
                // 反馈梳在 damp=0 时对带内频率有谐振放大（峰值 ≈ 1/(1-fb)），只验证稳定性不失控
                assertTrue("room=$room damp=$damp 峰值失控 $peak", peak < 30f)
            }
        }
    }

    private fun rms(samples: FloatArray): Double =
        sqrt(samples.fold(0.0) { acc, v -> acc + v.toDouble() * v } / samples.size)
}
