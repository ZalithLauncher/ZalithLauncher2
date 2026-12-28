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

package com.movtery.zalithlauncher.game.account.wardrobe.cape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

class CapePngValidatorTest {

    @Test
    fun `official 64x32 cape passes`() {
        val validated = validateCapePng(pngBytes(64, 32)) { true }
        assertEquals(64, validated.width)
        assertEquals(32, validated.height)
    }

    @Test
    fun `1 to 1 cape passes`() {
        val validated = validateCapePng(pngBytes(32, 32)) { true }
        assertEquals(32, validated.width)
    }

    @Test
    fun `non png bytes are rejected`() {
        assertThrows(InvalidCapeException::class.java) {
            validateCapePng("not a png".toByteArray()) { true }
        }
    }

    @Test
    fun `other aspect ratios are rejected`() {
        assertThrows(InvalidCapeException::class.java) {
            validateCapePng(pngBytes(96, 32)) { true }
        }
    }

    @Test
    fun `undersized capes are rejected`() {
        assertThrows(InvalidCapeException::class.java) {
            validateCapePng(pngBytes(16, 16)) { true }
        }
    }

    @Test
    fun `oversized capes are rejected`() {
        assertThrows(InvalidCapeException::class.java) {
            validateCapePng(pngBytes(4096, 2048)) { true }
        }
    }

    @Test
    fun `undecodable capes are rejected`() {
        assertThrows(InvalidCapeException::class.java) {
            validateCapePng(pngBytes(64, 32)) { false }
        }
    }

    private fun pngBytes(width: Int, height: Int): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val output = ByteArrayOutputStream()
        ImageIO.write(image, "png", output)
        return output.toByteArray()
    }
}
