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

import com.movtery.zalithlauncher.game.renderer.config.NumberSliderGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileGluesGlslCacheScaleTest {
    @Test
    fun baseCeilingUsesRamAndHardBounds() {
        assertEquals(64, MobileGluesGlslCacheScale.baseCeiling(0))
        assertEquals(64, MobileGluesGlslCacheScale.baseCeiling(gibibytes(1)))
        assertEquals(1024, MobileGluesGlslCacheScale.baseCeiling(gibibytes(16)))
        assertEquals(8192, MobileGluesGlslCacheScale.baseCeiling(gibibytes(256)))
    }

    @Test
    fun existingLargeValueRaisesCeiling() {
        assertEquals(10000, MobileGluesGlslCacheScale.ceiling(10000, gibibytes(16)))
        assertEquals(200f, MobileGluesGlslCacheScale.toPosition(10000, 10000), 0f)
    }

    @Test
    fun disabledAndEndpointValuesMatchPluginWireValues() {
        assertEquals(-1, MobileGluesGlslCacheScale.toValue(0f, 1024))
        assertEquals(0f, MobileGluesGlslCacheScale.toPosition(-1, 1024), 0f)
        assertEquals(1, MobileGluesGlslCacheScale.toValue(1f, 1024))
        assertEquals(1024, MobileGluesGlslCacheScale.toValue(200f, 1024))
        assertEquals(1f, MobileGluesGlslCacheScale.toPosition(1, 1024), 0f)
        assertEquals(200f, MobileGluesGlslCacheScale.toPosition(1024, 1024), 0f)
    }

    @Test
    fun quadraticMappingMatchesKnownMiddlePosition() {
        assertEquals(254, MobileGluesGlslCacheScale.toValue(100f, 1024))
        assertEquals(100f, MobileGluesGlslCacheScale.toPosition(254, 1024), 0.05f)
    }

    @Test
    fun sliderUsesContinuousPositionsWithoutSteps() {
        assertEquals(0f..200f, MobileGluesGlslCacheScale.positionRange)
        assertEquals(0, MobileGluesGlslCacheScale.steps)
    }

    @Test
    fun continuousPositionsAreNotRoundedToWholeSteps() {
        assertNotEquals(
            MobileGluesGlslCacheScale.toValue(100f, 1024),
            MobileGluesGlslCacheScale.toValue(100.25f, 1024)
        )
        assertTrue(MobileGluesGlslCacheScale.toPosition(32, 1024) % 1f != 0f)
    }

    @Test
    fun gestureFreezesCeilingUntilDragFinishes() {
        val gesture = NumberSliderGesture(MobileGluesGlslCacheScale, gibibytes(16))
        val firstValue = gesture.onPositionChange(100f, 4096)
        assertEquals(MobileGluesGlslCacheScale.toValue(100f, 4096), firstValue)
        assertEquals(4096, gesture.ceiling)

        val secondValue = gesture.onPositionChange(50f, firstValue)
        assertEquals(MobileGluesGlslCacheScale.toValue(50f, 4096), secondValue)
        assertEquals(
            MobileGluesGlslCacheScale.toValue(50f, 4096),
            gesture.valueAt(50f, secondValue)
        )

        gesture.finish()
        assertNull(gesture.position)
        assertNull(gesture.ceiling)
        assertEquals(
            MobileGluesGlslCacheScale.toPosition(64, 1024),
            gesture.positionFor(64),
            0f
        )
    }

    private fun gibibytes(value: Int): Long = value * 1024L * 1024L * 1024L
}
