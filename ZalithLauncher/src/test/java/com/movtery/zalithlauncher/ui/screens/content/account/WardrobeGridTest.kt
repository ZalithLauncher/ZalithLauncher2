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

package com.movtery.zalithlauncher.ui.screens.content.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WardrobeGridTest {

    @Test
    fun `column count keeps phone layout unchanged`() {
        assertEquals(2, computeWardrobeColumnCount(300f))
        assertEquals(3, computeWardrobeColumnCount(340f))
    }

    @Test
    fun `column count grows slots before adding columns on tablets`() {
        assertEquals(6, computeWardrobeColumnCount(824f))
        assertEquals(8, computeWardrobeColumnCount(1048f))
    }

    @Test
    fun `column count coerces tiny widths to a single column`() {
        assertEquals(1, computeWardrobeColumnCount(0f))
        assertEquals(1, computeWardrobeColumnCount(50f))
        assertEquals(1, computeWardrobeColumnCount(96f))
    }

    @Test
    fun `column count prefers fewer columns where the band has no solution`() {
        // 可用宽处于 (160, 204) 时 1 列超上限、2 列破下限，维持旧行为取 1 列
        assertEquals(1, computeWardrobeColumnCount(180f))
        assertEquals(1, computeWardrobeColumnCount(203f))
        assertEquals(2, computeWardrobeColumnCount(204f))
    }

    @Test
    fun `slot width stays inside the band for any width from 204dp up`() {
        var width = 204f
        while (width <= 4096f) {
            val columns = computeWardrobeColumnCount(width)
            val slotWidth = computeWardrobeSlotWidthDp(width, columns)
            assertTrue(
                "slot width $slotWidth out of band for available width $width",
                slotWidth in (WARDROBE_SLOT_MIN_WIDTH_DP - 0.05f)..(WARDROBE_SLOT_MAX_WIDTH_DP + 0.05f)
            )
            width += 7f
        }
    }

    @Test
    fun `slot width splits the available width evenly`() {
        assertEquals(300f, computeWardrobeSlotWidthDp(300f, 1), 0.001f)
        assertEquals(144f, computeWardrobeSlotWidthDp(300f, 2), 0.001f)
        assertEquals(105.333f, computeWardrobeSlotWidthDp(340f, 3), 0.001f)
        assertEquals(127.333f, computeWardrobeSlotWidthDp(824f, 6), 0.001f)
    }

    @Test
    fun `render width quantizes up to 64px steps`() {
        assertEquals(256, computeWardrobeRenderWidthPx(96f, 2f))
        assertEquals(320, computeWardrobeRenderWidthPx(128f, 2f))
        assertEquals(320, computeWardrobeRenderWidthPx(144f, 2f))
    }

    @Test
    fun `render width clamps to the 256 to 512 range`() {
        assertEquals(256, computeWardrobeRenderWidthPx(96f, 1f))
        assertEquals(512, computeWardrobeRenderWidthPx(160f, 3f))
        assertEquals(512, computeWardrobeRenderWidthPx(400f, 3f))
    }

    @Test
    fun `render width never shrinks as slots grow at the same density`() {
        var previous = 0
        var width = 96f
        while (width <= 200f) {
            val renderWidth = computeWardrobeRenderWidthPx(width, 2f)
            assertTrue(renderWidth >= previous)
            previous = renderWidth
            width += 3f
        }
    }
}
