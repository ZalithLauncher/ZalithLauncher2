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

import java.io.File
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultSkinsTest {
    private val assetsRoot = File("src/main/assets")

    @Test
    fun slotsUseRequiredOrder() {
        assertEquals(
            listOf("alex", "ari", "efe", "kai", "makena", "noor", "steve", "sunny", "zuri"),
            DefaultSkins.slots.map(DefaultSkin::id)
        )
    }

    @Test
    fun slotsUseRepresentativeArmModels() {
        val wide = setOf("steve", "ari", "zuri", "sunny", "kai")
        DefaultSkins.slots.forEach { skin ->
            val expected = if (skin.id in wide) SkinModelType.STEVE else SkinModelType.ALEX
            assertEquals(skin.id, expected, skin.defaultModel)
            assertEquals(skin.id, expected, skin.defaultVariant.model)
            assertTrue(
                skin.id,
                skin.defaultVariant.assetPath.startsWith(
                    if (expected == SkinModelType.STEVE) "wardrobe/wide/" else "wardrobe/slim/"
                )
            )
        }
        assertEquals(DefaultSkins.STEVE, DefaultSkins.emptySlot)
        assertEquals(SkinModelType.STEVE, DefaultSkins.emptySlot.defaultModel)
    }

    @Test
    fun representativeHashesAndAssetPathsMatchPackagedPngs() {
        val expected = mapOf(
            "alex" to ("99391ed9dff9581ec88daf23b9b028adc9ac91f52889edcff1c982d0923c0cff" to "wardrobe/slim/alex.png"),
            "ari" to ("b77bfca4ff607c1d72ad26867549fb7f0a9317c0811424a189d72cd0d47ca32a" to "wardrobe/wide/ari.png"),
            "efe" to ("fa3569f027caadcc17efbb1b46f8d0f2830c408cafc774e1f3bf573f4bb7c419" to "wardrobe/slim/efe.png"),
            "kai" to ("f5b3af3440257759f074ae07b630a65195d7222241dc7af1189b954cf7fc3f76" to "wardrobe/wide/kai.png"),
            "makena" to ("197307bf92fb9d3adb5808593c88e48ab152335cc4276db4127ccb82d010ca68" to "wardrobe/slim/makena.png"),
            "noor" to ("09f9306ed924b1adbb97837d4ca8d09d7057731a26cdecd2076bc8601f752589" to "wardrobe/slim/noor.png"),
            "steve" to ("06628f9cef88520da742ab280a01677ce17c99717f964ed89ed791673121094c" to "wardrobe/wide/steve.png"),
            "sunny" to ("c1cf854c5c244a9f07e84b2faba067c20d3cb1156899ca43f85f0efc9a954270" to "wardrobe/wide/sunny.png"),
            "zuri" to ("adc7f1b62cdf791096493d14c3edc8b36fd940e4bf10093fc48f461b0f0a3dba" to "wardrobe/wide/zuri.png")
        )
        assertEquals(expected.keys, DefaultSkins.slots.map(DefaultSkin::id).toSet())
        DefaultSkins.slots.forEach { skin ->
            val (hash, path) = expected.getValue(skin.id)
            assertEquals(skin.id, hash, skin.defaultVariant.sha256)
            assertEquals(skin.id, path, skin.defaultVariant.assetPath)
            val asset = File(assetsRoot, path)
            assertTrue(asset.absolutePath, asset.isFile)
            assertEquals(skin.id, hash, sha256(asset.readBytes()))
        }
    }

    @Test
    fun allWideAndSlimVariantsArePackaged() {
        val names = listOf("alex", "ari", "efe", "kai", "makena", "noor", "steve", "sunny", "zuri")
        for (arm in listOf("wide", "slim")) {
            for (name in names) {
                assertTrue(File(assetsRoot, "wardrobe/$arm/$name.png").isFile)
            }
        }
    }

    @Test
    fun variantsCoverBothArmModelsWithPackagedHashes() {
        DefaultSkins.slots.forEach { skin ->
            for (model in listOf(SkinModelType.STEVE, SkinModelType.ALEX)) {
                val variant = skin.variantFor(model)
                assertEquals(skin.id, model, variant.model)
                assertEquals(skin.id, DefaultSkins.findByHash(variant.sha256)?.id)
                assertEquals(skin.id, model, DefaultSkins.findVariantModelByHash(variant.sha256))
                val asset = File(assetsRoot, variant.assetPath)
                assertTrue(asset.absolutePath, asset.isFile)
                assertEquals(skin.id, variant.sha256, sha256(asset.readBytes()))
                assertTrue(
                    variant.assetPath,
                    variant.assetPath.startsWith(
                        if (model == SkinModelType.STEVE) "wardrobe/wide/" else "wardrobe/slim/"
                    )
                )
            }
            // 两种臂型是不同的皮肤文件
            assertNotEquals(skin.id, skin.wide.sha256, skin.slim.sha256)
        }
        assertNull(DefaultSkins.findByHash("deadbeef"))
        assertNull(DefaultSkins.findVariantModelByHash("deadbeef"))
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
