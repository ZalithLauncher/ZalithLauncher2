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

package com.movtery.zalithlauncher.game.download.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class WindowedPeakTest {

    private class FakeClock {
        var nanos = 0L
        fun advanceSeconds(seconds: Long) {
            nanos += seconds * 1_000_000_000L
        }
        fun now(): Long = nanos
    }

    private fun peak(capacity: Int, ttlSeconds: Long, clock: FakeClock) =
        WindowedPeak(capacity, ttlSeconds * 1_000_000_000L, clock::now)

    @Test
    fun `empty window peaks at zero`() {
        assertEquals(0L, peak(60, 75, FakeClock()).peak())
    }

    @Test
    fun `peak is the max of live samples`() {
        val clock = FakeClock()
        val peak = peak(60, 75, clock)
        peak.record(3)
        peak.record(9)
        clock.advanceSeconds(1)
        peak.record(4)
        assertEquals(9L, peak.peak())
    }

    @Test
    fun `samples expire after the ttl`() {
        val clock = FakeClock()
        val peak = peak(60, 75, clock)
        peak.record(9)
        clock.advanceSeconds(70)
        peak.record(2)
        //t=74s：9 尚未过期，峰值为 9
        clock.advanceSeconds(4)
        assertEquals(9L, peak.peak())
        //t=76s：9 已过期，只剩 2
        clock.advanceSeconds(2)
        assertEquals(2L, peak.peak())
    }

    @Test
    fun `idle gap longer than the ttl resets the peak to zero`() {
        val clock = FakeClock()
        val peak = peak(60, 75, clock)
        peak.record(100)
        //批次间空闲超过 TTL：上一批次的峰值不得带入下一批次
        clock.advanceSeconds(120)
        assertEquals(0L, peak.peak())
    }

    @Test
    fun `wraparound keeps only the newest capacity samples`() {
        val clock = FakeClock()
        val peak = peak(3, 1000, clock)
        peak.record(9)
        peak.record(1)
        peak.record(2)
        //容量 3，第 4 个样本按位置覆盖最旧的 9
        peak.record(3)
        assertEquals(3L, peak.peak())
    }
}
