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
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** 母线滤波：频率选择性与数值稳定性 */
class FilterEffectTest {

    private val rate = 48_000

    private fun render(effect: FilterEffect, input: FloatArray): FloatArray {
        val bufL = input.copyOf()
        val bufR = FloatArray(input.size)
        effect.process(bufL, bufR, input.size)
        return bufL
    }

    @Test
    fun `lowpass attenuates high frequency sine`() {
        val effect = FilterEffect(rate)
        effect.apply(FilterConfig(enabled = true, lowpassHz = 1_000f))
        val input = sine(15_000f, 4_800)
        val output = render(effect, input)
        assertTrue("rms=${rms(output)}", rms(output) < rms(input) * 0.01)
    }

    @Test
    fun `lowpass passes low frequency sine`() {
        val effect = FilterEffect(rate)
        effect.apply(FilterConfig(enabled = true, lowpassHz = 10_000f))
        val input = sine(200f, 4_800)
        val output = render(effect, input)
        val ratio = rms(output) / rms(input)
        assertEquals(1.0, ratio, 0.1)
    }

    @Test
    fun `highpass attenuates low frequency sine`() {
        val effect = FilterEffect(rate)
        effect.apply(FilterConfig(enabled = true, highpassHz = 2_000f))
        val input = sine(100f, 4_800)
        val output = render(effect, input)
        assertTrue("rms=${rms(output)}", rms(output) < rms(input) * 0.01)
    }

    @Test
    fun `highpass passes high frequency sine`() {
        val effect = FilterEffect(rate)
        effect.apply(FilterConfig(enabled = true, highpassHz = 100f))
        val input = sine(5_000f, 4_800)
        val output = render(effect, input)
        val ratio = rms(output) / rms(input)
        assertEquals(1.0, ratio, 0.1)
    }

    @Test
    fun `silence stays silent`() {
        val effect = FilterEffect(rate)
        effect.apply(FilterConfig(enabled = true, lowpassHz = 500f, highpassHz = 1_000f))
        val output = render(effect, FloatArray(rate))
        assertEquals(0.0, rms(output), 0.0)
    }

    @Test
    fun `random input stays finite across blocks`() {
        val effect = FilterEffect(rate)
        effect.apply(FilterConfig(enabled = true, lowpassHz = 300f, highpassHz = 4_000f))
        val random = Random(42)
        val block = FloatArray(2_400)
        val bufR = FloatArray(2_400)
        repeat(40) {
            for (i in block.indices) block[i] = random.nextFloat() * 2f - 1f
            bufR.fill(0f)
            effect.process(block, bufR, block.size)
            for (v in block) assertTrue(v.isFinite())
        }
    }

    @Test
    fun `lowpass has minus three decibels at cutoff`() {
        val effect = FilterEffect(rate)
        effect.apply(FilterConfig(enabled = true, lowpassHz = 1_000f))
        val input = sine(1_000f, rate * 2)
        val output = render(effect, input)
        val ratio = rms(output.copyOfRange(rate, rate * 2)) / rms(input.copyOfRange(rate, rate * 2))
        assertEquals(sqrt(0.5), ratio, 0.02)
    }

    @Test
    fun `highpass has minus three decibels at cutoff`() {
        val effect = FilterEffect(rate)
        effect.apply(FilterConfig(enabled = true, highpassHz = 1_000f))
        val input = sine(1_000f, rate * 2)
        val output = render(effect, input)
        val ratio = rms(output.copyOfRange(rate, rate * 2)) / rms(input.copyOfRange(rate, rate * 2))
        assertEquals(sqrt(0.5), ratio, 0.02)
    }

    private fun sine(freq: Float, frames: Int): FloatArray =
        FloatArray(frames) { (0.8 * sin(2.0 * PI * freq * it / rate)).toFloat() }

    private fun rms(samples: FloatArray): Double =
        sqrt(samples.fold(0.0) { acc, v -> acc + v.toDouble() * v } / samples.size)
}
