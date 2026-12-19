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

package com.movtery.zalithlauncher.game.account.wardrobe.skin

import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private val PNG_SIGNATURE = byteArrayOf(
    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
)
private val OPAQUE_PIXEL = 0xFF336699.toInt()

private data class SlimRegion(val left: Int, val top: Int, val right: Int, val bottom: Int)

private val SLIM_REGIONS = listOf(
    SlimRegion(50, 16, 52, 20),
    SlimRegion(54, 20, 56, 32),
    SlimRegion(42, 48, 44, 52),
    SlimRegion(46, 52, 48, 64)
)

class SkinPngValidatorTest {
    @Test
    fun acceptsStandardAndProportionalHdDimensions() {
        assertValid(64, 64, SkinType.DualLayer, isHd = false)
        assertValid(64, 32, SkinType.Classic, isHd = false)
        assertValid(128, 128, SkinType.DualLayer, isHd = true)
        assertValid(128, 64, SkinType.Classic, isHd = true)
        assertValid(96, 96, SkinType.DualLayer, isHd = true)
        assertValid(96, 48, SkinType.Classic, isHd = true)
    }

    @Test
    fun rejectsUnsupportedAspectRatio() {
        assertInvalid(png(128, 96))
        assertInvalid(png(96, 64))
    }

    @Test
    fun rejectsImagesBelowMinimumWidth() {
        assertInvalid(png(32, 32))
        assertInvalid(png(32, 16))
        assertInvalid(png(63, 63))
    }

    @Test
    fun detectsSlimModelAtStandardAndScaledResolutions() {
        for (width in listOf(64, 96, 128)) {
            val result = validate(png(width, width, slim = true))
            assertTrue("Expected a slim model at ${width}x$width", result.isSlim)
            assertEquals(width > 64, result.isHd)
        }
    }

    @Test
    fun detectsWideModelWhenScaledSlimRegionsAreOpaque() {
        for (width in listOf(64, 96, 128)) {
            val result = validate(png(width, width))
            assertFalse("Expected a wide model at ${width}x$width", result.isSlim)
        }
    }

    @Test
    fun twoToOneSkinsAreNeverSlim() {
        for (dimensions in listOf(64 to 32, 128 to 64)) {
            val (width, height) = dimensions
            val result = validate(png(width, height, transparent = true))
            assertEquals(SkinType.Classic, result.type)
            assertFalse(result.isSlim)
        }
    }

    @Test
    fun rejectsEveryInvalidPngSignatureByte() {
        val valid = png(64, 64)
        for (index in PNG_SIGNATURE.indices) {
            val invalid = valid.copyOf()
            invalid[index] = (invalid[index] + 1).toByte()
            assertInvalid(invalid)
        }
    }

    @Test
    fun rejectsCorruptPngPixelData() {
        assertInvalid(png(64, 64).copyOf(40))
    }

    @Test
    fun rejectsExcessivePixelCountBeforeDecoding() {
        assertThrows(InvalidSkinException::class.java) {
            validateSkinPng(pngHeader(2049, 2049)) {
                throw AssertionError("The decoder must not be called for an excessive image")
            }
        }
    }

    private fun assertValid(width: Int, height: Int, type: SkinType, isHd: Boolean) {
        val result = validate(png(width, height))
        assertEquals(type, result.type)
        assertEquals(width, result.width)
        assertEquals(height, result.height)
        assertEquals(isHd, result.isHd)
        assertFalse(result.isSlim)
    }

    private fun assertInvalid(png: ByteArray) {
        assertThrows(InvalidSkinException::class.java) { validate(png) }
    }

    private fun validate(png: ByteArray): ValidatedSkinPng =
        validateSkinPng(png, ::decodeJvmSkinPng)

    private fun decodeJvmSkinPng(png: ByteArray): DecodedSkinPng {
        val image = ImageIO.read(ByteArrayInputStream(png))
            ?: throw IOException("No PNG decoder available")
        return object : DecodedSkinPng {
            override val width: Int = image.width
            override val height: Int = image.height

            override fun getPixel(x: Int, y: Int): Int = image.getRGB(x, y)

            override fun close() = image.flush()
        }
    }

    private fun png(width: Int, height: Int, slim: Boolean = false, transparent: Boolean = false): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        try {
            val color = if (transparent) 0 else OPAQUE_PIXEL
            val pixels = IntArray(width * height) { color }
            image.setRGB(0, 0, width, height, pixels, 0, width)
            if (slim) clearScaledSlimRegions(image)
            return ByteArrayOutputStream().use { output ->
                check(ImageIO.write(image, "png", output))
                output.toByteArray()
            }
        } finally {
            image.flush()
        }
    }

    private fun clearScaledSlimRegions(image: BufferedImage) {
        val scale = image.width / 64.0
        for (region in SLIM_REGIONS) {
            val left = floor(region.left * scale).toInt()
            val top = floor(region.top * scale).toInt()
            val right = ceil(region.right * scale).toInt()
            val bottom = ceil(region.bottom * scale).toInt()
            for (y in top until bottom) {
                for (x in left until right) {
                    image.setRGB(x, y, 0)
                }
            }
        }
    }

    private fun pngHeader(width: Int, height: Int): ByteArray {
        val header = ByteArray(33)
        PNG_SIGNATURE.copyInto(header)
        header.writeBigEndianInt(8, 13)
        byteArrayOf(0x49, 0x48, 0x44, 0x52).copyInto(header, 12)
        header.writeBigEndianInt(16, width)
        header.writeBigEndianInt(20, height)
        return header
    }

    private fun ByteArray.writeBigEndianInt(offset: Int, value: Int) {
        repeat(4) { index ->
            this[offset + index] = (value ushr (24 - index * 8)).toByte()
        }
    }
}
