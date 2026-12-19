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

import com.movtery.zalithlauncher.game.account.wardrobe.shared.rawPngSha256
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class WardrobeModelsTest {
    @Test
    fun configUsesStableSerializedNames() {
        val json = Json { encodeDefaults = true }
        val config = WardrobeSkinConfig(
            model = WardrobeModel.CLASSIC,
            group = WardrobeGroup.LIBRARY
        )
        assertEquals(
            """{"model":"classic","group":"library","hd":false,"lastUsedAt":0}""",
            json.encodeToString(WardrobeSkinConfig.serializer(), config)
        )
        assertEquals("none", serializedModel(json, WardrobeModel.NONE))
        assertEquals("slim", serializedModel(json, WardrobeModel.SLIM))
    }

    @Test
    fun onlineBindingStoresOnlyItsOwner() {
        val json = Json {
            encodeDefaults = true
            classDiscriminator = "type"
        }
        assertEquals(
            """{"type":"online","ownerAccountUniqueUUID":"owner"}""",
            json.encodeToString(
                OfflineSkinBinding.serializer(),
                OfflineSkinBinding.Online("owner")
            )
        )
    }

    @Test
    fun rawBytesDetermineEntryHash() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            rawPngSha256("abc".toByteArray())
        )
    }

    @Test
    fun librarySortsUsageBeforeImportTime() {
        val entries = listOf(
            entry("old-unused", lastUsedAt = 0, addedAt = 100),
            entry("recently-used", lastUsedAt = 300, addedAt = 100),
            entry("new-unused", lastUsedAt = 0, addedAt = 400),
            entry("previously-used", lastUsedAt = 200, addedAt = 500)
        )
        assertEquals(
            listOf("recently-used", "previously-used", "new-unused", "old-unused"),
            sortWardrobeLibrary(entries).map(WardrobeEntry::sha256)
        )
    }

    private fun serializedModel(json: Json, model: WardrobeModel): String {
        val config = WardrobeSkinConfig(model, WardrobeGroup.LIBRARY)
        return json.encodeToString(WardrobeSkinConfig.serializer(), config)
            .substringAfter("\"model\":\"").substringBefore('"')
    }

    private fun entry(hash: String, lastUsedAt: Long, addedAt: Long) = WardrobeEntry(
        sha256 = hash,
        config = WardrobeSkinConfig(
            model = WardrobeModel.CLASSIC,
            group = WardrobeGroup.LIBRARY,
            lastUsedAt = lastUsedAt
        ),
        skinFile = File("$hash.png"),
        configFile = File("config.json"),
        addedAt = addedAt
    )
}
