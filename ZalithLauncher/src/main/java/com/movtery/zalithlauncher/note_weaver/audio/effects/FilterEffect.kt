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

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 低通/高通母线滤波：每声道 RBJ biquad 各一节串联
 */
class FilterEffect(private val sampleRate: Int) : MasterEffect {
    private val lowpassL = Biquad()
    private val lowpassR = Biquad()
    private val highpassL = Biquad()
    private val highpassR = Biquad()
    private val mix = SmoothedFloat(0f)
    private var lowpassHz = Float.NaN
    private var highpassHz = Float.NaN
    private var initialized = false

    /** 应用参数 */
    fun apply(config: FilterConfig) {
        val nyquist = sampleRate / 2f
        val immediate = !initialized
        val lowpass = config.lowpassHz.coerceIn(MIN_CUTOFF_HZ, nyquist - 1f)
        val highpass = config.highpassHz.coerceIn(MIN_CUTOFF_HZ, nyquist - 1f)
        // 仅重算发生变化的截止频率
        if (lowpass != lowpassHz) {
            lowpassHz = lowpass
            lowpassL.setLowpass(lowpass, sampleRate.toFloat(), immediate)
            lowpassR.setLowpass(lowpass, sampleRate.toFloat(), immediate)
        }
        if (highpass != highpassHz) {
            highpassHz = highpass
            highpassL.setHighpass(highpass, sampleRate.toFloat(), immediate)
            highpassR.setHighpass(highpass, sampleRate.toFloat(), immediate)
        }
        mix.setTarget(if (config.enabled) 1f else 0f, immediate)
    }

    override fun process(bufL: FloatArray, bufR: FloatArray, frames: Int) {
        initialized = true
        if (mix.value == 0f && mix.target == 0f) return
        for (i in 0 until frames) {
            val dryL = bufL[i]
            val dryR = bufR[i]
            val wetL = highpassL.process(lowpassL.process(dryL))
            val wetR = highpassR.process(lowpassR.process(dryR))
            val gain = mix.next()
            bufL[i] = dryL + (wetL - dryL) * gain
            bufR[i] = dryR + (wetR - dryR) * gain
        }
        if (mix.value == 0f && mix.target == 0f) clearHistory()
    }

    override fun reset() {
        clearHistory()
        lowpassL.snapCoefficients()
        lowpassR.snapCoefficients()
        highpassL.snapCoefficients()
        highpassR.snapCoefficients()
        mix.snap()
        initialized = false
    }

    private fun clearHistory() {
        lowpassL.reset()
        lowpassR.reset()
        highpassL.reset()
        highpassR.reset()
    }

    override fun hasAudibleTail(): Boolean = false

    companion object {
        private const val MIN_CUTOFF_HZ = 10f
    }
}

/** 单声道 RBJ biquad（direct form I），Q 固定 1/√2 */
internal class Biquad {
    private val b0 = SmoothedFloat(1f)
    private val b1 = SmoothedFloat(0f)
    private val b2 = SmoothedFloat(0f)
    private val a1 = SmoothedFloat(0f)
    private val a2 = SmoothedFloat(0f)
    private var x1 = 0f
    private var x2 = 0f
    private var y1 = 0f
    private var y2 = 0f

    fun process(x: Float): Float {
        val y = b0.next() * x + b1.next() * x1 + b2.next() * x2 - a1.next() * y1 - a2.next() * y2
        x2 = x1
        x1 = x
        y2 = y1
        y1 = y
        return y
    }

    fun reset() {
        x1 = 0f
        x2 = 0f
        y1 = 0f
        y2 = 0f
    }

    fun snapCoefficients() {
        b0.snap()
        b1.snap()
        b2.snap()
        a1.snap()
        a2.snap()
    }

    fun setLowpass(freq: Float, sampleRate: Float, immediate: Boolean) {
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW0 = cos(w0).toFloat()
        val alpha = (sin(w0) / (2.0 * Q)).toFloat()
        val a0 = 1f + alpha
        setCoefficients(
            b0 = ((1f - cosW0) / 2f) / a0,
            b1 = (1f - cosW0) / a0,
            b2 = ((1f - cosW0) / 2f) / a0,
            a1 = (-2f * cosW0) / a0,
            a2 = (1f - alpha) / a0,
            immediate = immediate
        )
    }

    fun setHighpass(freq: Float, sampleRate: Float, immediate: Boolean) {
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW0 = cos(w0).toFloat()
        val alpha = (sin(w0) / (2.0 * Q)).toFloat()
        val a0 = 1f + alpha
        setCoefficients(
            b0 = ((1f + cosW0) / 2f) / a0,
            b1 = (-(1f + cosW0)) / a0,
            b2 = ((1f + cosW0) / 2f) / a0,
            a1 = (-2f * cosW0) / a0,
            a2 = (1f - alpha) / a0,
            immediate = immediate
        )
    }

    private fun setCoefficients(b0: Float, b1: Float, b2: Float, a1: Float, a2: Float, immediate: Boolean) {
        this.b0.setTarget(b0, immediate)
        this.b1.setTarget(b1, immediate)
        this.b2.setTarget(b2, immediate)
        this.a1.setTarget(a1, immediate)
        this.a2.setTarget(a2, immediate)
    }

    companion object {
        private val Q = 1.0 / sqrt(2.0)
    }
}
