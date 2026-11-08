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

import java.util.Arrays
import kotlin.math.abs

/**
 * Freeverb 混响
 */
class FreeverbEffect(private val sampleRate: Int) : MasterEffect {
    private val combsL = Array(COMB_TUNINGS_L.size) { Comb(scaledLength(COMB_TUNINGS_L[it])) }
    private val combsR = Array(COMB_TUNINGS_R.size) { Comb(scaledLength(COMB_TUNINGS_R[it])) }
    private val allpassesL = Array(ALLPASS_TUNINGS_L.size) { Allpass(scaledLength(ALLPASS_TUNINGS_L[it])) }
    private val allpassesR = Array(ALLPASS_TUNINGS_R.size) { Allpass(scaledLength(ALLPASS_TUNINGS_R[it])) }
    private val wet = SmoothedFloat(0f)
    private val feedback = SmoothedFloat(0f)
    private val damping = SmoothedFloat(0f)
    private var initialized = false

    /** 应用参数 */
    fun apply(config: ReverbConfig) {
        val immediate = !initialized
        // 房间大小映射为梳状反馈，阻尼映射为梳内低通深度
        feedback.setTarget(config.roomSize.coerceIn(0f, 1f) * 0.75f + 0.15f, immediate)
        damping.setTarget(config.damping.coerceIn(0f, 1f) * 0.4f, immediate)
        wet.setTarget(if (config.enabled) config.wet.coerceIn(0f, 1f) * WET_SCALE else 0f, immediate)
    }

    override fun process(bufL: FloatArray, bufR: FloatArray, frames: Int) {
        initialized = true
        if (wet.value == 0f && wet.target == 0f) return
        for (i in 0 until frames) {
            val inL = bufL[i]
            val inR = bufR[i]
            val feedbackNow = feedback.next()
            val dampingNow = damping.next()
            val wetNow = wet.next()
            var tailL = 0f
            var tailR = 0f
            for (index in combsL.indices) tailL += combsL[index].process(inL, feedbackNow, dampingNow)
            for (index in combsR.indices) tailR += combsR[index].process(inR, feedbackNow, dampingNow)
            for (index in allpassesL.indices) tailL = allpassesL[index].process(tailL)
            for (index in allpassesR.indices) tailR = allpassesR[index].process(tailR)
            bufL[i] = inL + tailL * wetNow
            bufR[i] = inR + tailR * wetNow
        }
        if (wet.value == 0f && wet.target == 0f) clearDelayLines()
    }

    override fun reset() {
        clearDelayLines()
        wet.snap()
        feedback.snap()
        damping.snap()
        initialized = false
    }

    private fun clearDelayLines() {
        for (comb in combsL) comb.reset()
        for (comb in combsR) comb.reset()
        for (allpass in allpassesL) allpass.reset()
        for (allpass in allpassesR) allpass.reset()
    }

    override fun hasAudibleTail(): Boolean {
        if (wet.value <= 0f && wet.target <= 0f) return false
        for (comb in combsL) if (comb.hasAudibleTail()) return true
        for (comb in combsR) if (comb.hasAudibleTail()) return true
        for (allpass in allpassesL) if (allpass.hasAudibleTail()) return true
        for (allpass in allpassesR) if (allpass.hasAudibleTail()) return true
        return false
    }

    /** 44100Hz 基准调谐换算到实际采样率 */
    private fun scaledLength(tuning: Int): Int =
        (tuning * sampleRate / 44100.0).toInt().coerceAtLeast(1)

    /** 反馈梳状滤波器：串联一个一阶低通做高频阻尼 */
    private class Comb(length: Int) {
        private val buffer = FloatArray(length)
        private var bufIdx = 0
        private var filterStore = 0f

        fun process(input: Float, feedback: Float, damping: Float): Float {
            val output = buffer[bufIdx]
            // 微小直流偏移让衰减尾远离 denormal 区间，防止 ARM 端性能塌陷
            filterStore = output * (1f - damping) + filterStore * damping + DENOISE_OFFSET
            buffer[bufIdx] = input + filterStore * feedback
            if (++bufIdx == buffer.size) bufIdx = 0
            return output
        }

        fun reset() {
            Arrays.fill(buffer, 0f)
            bufIdx = 0
            filterStore = 0f
        }

        fun hasAudibleTail(): Boolean {
            if (abs(filterStore) > EFFECT_TAIL_THRESHOLD) return true
            for (value in buffer) if (abs(value) > EFFECT_TAIL_THRESHOLD) return true
            return false
        }
    }

    /** 全通滤波器 */
    private class Allpass(length: Int) {
        private val buffer = FloatArray(length)
        private var bufIdx = 0

        fun process(input: Float): Float {
            val bufOut = buffer[bufIdx]
            val output = bufOut - input
            buffer[bufIdx] = input + bufOut * ALLPASS_FEEDBACK
            if (++bufIdx == buffer.size) bufIdx = 0
            return output
        }

        fun reset() {
            Arrays.fill(buffer, 0f)
            bufIdx = 0
        }

        fun hasAudibleTail(): Boolean {
            for (value in buffer) if (abs(value) > EFFECT_TAIL_THRESHOLD) return true
            return false
        }
    }

    companion object {
        // Freeverb 经典调谐（44100Hz 基准，单位：样本），右声道整体 +23 错开
        private val COMB_TUNINGS_L = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        private val COMB_TUNINGS_R = intArrayOf(1139, 1211, 1300, 1379, 1445, 1514, 1580, 1640)
        private val ALLPASS_TUNINGS_L = intArrayOf(556, 441, 341, 225)
        private val ALLPASS_TUNINGS_R = intArrayOf(579, 464, 364, 248)

        private const val ALLPASS_FEEDBACK = 0.5f
        /** 湿声总增益：补偿 8 路梳状叠加的能量 */
        private const val WET_SCALE = 0.2f
        private const val DENOISE_OFFSET = 1e-20f
    }
}
