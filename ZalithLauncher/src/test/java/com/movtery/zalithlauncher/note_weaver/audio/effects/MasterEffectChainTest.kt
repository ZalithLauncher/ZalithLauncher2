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
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import kotlin.random.Random

/** 母线效果链：全关透传的回归保险与热切换稳定性 */
class MasterEffectChainTest {

    private val rate = 48_000

    @Test
    fun `all disabled passes through bit-identical`() {
        val chain = MasterEffectChain(rate)
        chain.apply(MasterEffectsConfig())
        val random = Random(1)
        val bufL = FloatArray(2_400) { random.nextFloat() * 2f - 1f }
        val bufR = FloatArray(2_400) { random.nextFloat() * 2f - 1f }
        val dryL = bufL.copyOf()
        val dryR = bufR.copyOf()

        chain.process(bufL, bufR, bufL.size)

        assertArrayEquals(dryL, bufL, 0f)
        assertArrayEquals(dryR, bufR, 0f)
    }

    @Test
    fun `enabled effects alter the signal`() {
        val chain = MasterEffectChain(rate)
        val random = Random(2)
        val bufL = FloatArray(2_400) { random.nextFloat() * 2f - 1f }
        val bufR = FloatArray(2_400) { random.nextFloat() * 2f - 1f }
        val dryL = bufL.copyOf()

        chain.apply(
            MasterEffectsConfig(
                filter = FilterConfig(enabled = true, lowpassHz = 6_000f),
                echo = EchoConfig(enabled = true),
                reverb = ReverbConfig(enabled = true)
            )
        )
        chain.process(bufL, bufR, bufL.size)

        var changed = 0
        for (i in bufL.indices) if (bufL[i] != dryL[i]) changed++
        assertTrue("效果开启后信号无变化", changed > bufL.size / 2)
    }

    @Test
    fun `hot swapping configs mid stream stays finite`() {
        val chain = MasterEffectChain(rate)
        val random = Random(3)
        val bufL = FloatArray(2_400)
        val bufR = FloatArray(2_400)
        val configs = listOf(
            MasterEffectsConfig(),
            MasterEffectsConfig(
                filter = FilterConfig(enabled = true, lowpassHz = 500f, highpassHz = 3_000f),
                echo = EchoConfig(enabled = true, delayMs = 613f, feedback = 0.85f, wet = 0.8f),
                reverb = ReverbConfig(enabled = true, roomSize = 1f, damping = 0f, wet = 1f)
            ),
            MasterEffectsConfig(
                filter = FilterConfig(enabled = true, lowpassHz = 100f),
                echo = EchoConfig(enabled = true, delayMs = 10f, feedback = 0f, wet = 1f),
                reverb = ReverbConfig(enabled = true, roomSize = 0f, damping = 1f, wet = 0.1f)
            )
        )
        for (block in 0 until 60) {
            chain.apply(configs[block % configs.size])
            for (i in bufL.indices) bufL[i] = random.nextFloat() * 2f - 1f
            bufR.fill(0f)
            chain.process(bufL, bufR, bufL.size)
            for (v in bufL) assertTrue("block=$block 出现非有限值", v.isFinite())
        }
    }

    @Test
    fun `reset clears accumulated tail`() {
        val chain = MasterEffectChain(rate)
        chain.apply(MasterEffectsConfig(echo = EchoConfig(enabled = true, feedback = 0.9f, wet = 1f)))
        val bufL = FloatArray(2_400).also { it[0] = 1f }
        val bufR = FloatArray(2_400)
        chain.process(bufL, bufR, bufL.size)

        chain.reset()
        bufL.fill(0f)
        bufR.fill(0f)
        chain.process(bufL, bufR, bufL.size)
        for (v in bufL) assertEquals(0f, v, 1e-9f)
    }

    @Test
    fun `disabled echo does not restore stale tail when reenabled`() {
        val enabled = MasterEffectsConfig(echo = EchoConfig(enabled = true, feedback = 0.9f, wet = 1f))
        val disabled = MasterEffectsConfig(echo = EchoConfig(enabled = false, feedback = 0.9f, wet = 1f))
        val chain = MasterEffectChain(rate)
        val bufL = FloatArray(2_400).also { it[0] = 1f }
        val bufR = FloatArray(2_400)
        chain.apply(enabled)
        chain.process(bufL, bufR, 100)

        chain.apply(disabled)
        bufL.fill(0f)
        chain.process(bufL, bufR, bufL.size)

        chain.apply(enabled)
        bufL.fill(0f)
        chain.process(bufL, bufR, bufL.size)
        for (v in bufL) assertEquals(0f, v, 1e-9f)
    }
}
