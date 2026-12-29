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

package com.movtery.zalithlauncher.game.renderer.renderers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileGluesGlslCacheRangeTest {
    @Test
    fun baseCeilingUsesRamAndHardBounds() {
        assertEquals(64, MobileGluesGlslCacheRange.baseCeiling(0))
        assertEquals(64, MobileGluesGlslCacheRange.baseCeiling(gibibytes(1)))
        assertEquals(1024, MobileGluesGlslCacheRange.baseCeiling(gibibytes(16)))
        assertEquals(8192, MobileGluesGlslCacheRange.baseCeiling(gibibytes(256)))
    }

    @Test
    fun rangeIncludesDisabledAndCurrentValue() {
        val range = MobileGluesGlslCacheRange.range(32, gibibytes(16))

        assertEquals(-1, range.first)
        assertEquals(1024, range.last)
        assertTrue(32 in range)
    }

    @Test
    fun existingLargeValueRaisesRangeEnd() {
        val range = MobileGluesGlslCacheRange.range(10000, gibibytes(16))

        assertEquals(10000, range.last)
        assertTrue(10000 in range)
    }

    @Test
    fun sliderUsesContinuousValuesWithoutSteps() {
        assertEquals(0, MobileGluesGlslCacheRange.steps)
    }

    @Test
    fun lowRamKeepsResetValueInRange() {
        val range = MobileGluesGlslCacheRange.range(32, gibibytes(1))

        assertEquals(-1, range.first)
        assertEquals(64, range.last)
        assertTrue(32 in range)
    }

    @Test
    fun resetRangeDoesNotRetainPreviousHighValue() {
        val totalRam = gibibytes(16)
        assertEquals(8192, MobileGluesGlslCacheRange.range(8192, totalRam).last)

        val resetRange = MobileGluesGlslCacheRange.range(32, totalRam)

        assertEquals(-1, resetRange.first)
        assertEquals(1024, resetRange.last)
        assertTrue(32 in resetRange)
    }

    private fun gibibytes(value: Int): Long = value * 1024L * 1024L * 1024L
}
