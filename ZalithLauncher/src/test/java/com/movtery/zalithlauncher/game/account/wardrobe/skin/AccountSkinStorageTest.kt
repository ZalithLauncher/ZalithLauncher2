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
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AccountSkinStorageTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun activeReplacementKeepsOwnerBindingAndOnlyOneGeneration() {
        val storage = storage()
        storage.writeBinding(OFFLINE_ID, OfflineSkinBinding.Online(OWNER_ID))
        commitActive(storage, "first".toByteArray(), lastSyncedAt = 100L)
        val secondBytes = "second".toByteArray()
        commitActive(
            storage,
            secondBytes,
            lastSyncedAt = 200L,
            model = WardrobeModel.SLIM
        )

        val active = checkNotNull(storage.readActiveOnlineEntry(OWNER_ID))
        assertArrayEquals(secondBytes, storage.readOnlineBytes(active))
        assertEquals(WardrobeModel.SLIM, active.config.model)
        assertEquals("active", active.skinFile.parentFile.name)
        assertEquals(OfflineSkinBinding.Online(OWNER_ID), storage.readBinding(OFFLINE_ID))
        assertEquals(200L, storage.onlineLastSyncedAt(OWNER_ID))
        val generations = File(File(storage.onlineRoot, OWNER_ID), "generations")
        assertEquals(1, generations.listFiles()?.count { it.isDirectory } ?: 0)
    }

    @Test
    fun discardedGenerationRetainsLastKnownGoodSnapshotAndBinding() {
        val storage = storage()
        val firstBytes = "first".toByteArray()
        commitActive(storage, firstBytes, lastSyncedAt = 100L)
        storage.writeBinding(OFFLINE_ID, OfflineSkinBinding.Online(OWNER_ID))

        val prepared = storage.prepareOnlineGeneration(OWNER_ID, 200L, emptyMap())
        val replacement = "replacement".toByteArray()
        storage.writeOnlineEntry(prepared, config(replacement), replacement)
        storage.discardOnlineGeneration(prepared)

        val active = checkNotNull(storage.readActiveOnlineEntry(OWNER_ID))
        assertArrayEquals(firstBytes, storage.readOnlineBytes(active))
        assertEquals(100L, storage.onlineLastSyncedAt(OWNER_ID))
        assertEquals(OfflineSkinBinding.Online(OWNER_ID), storage.readBinding(OFFLINE_ID))
    }

    @Test
    fun emptyGenerationClearsOnlyBindingsForItsOwner() {
        val storage = storage()
        commitActive(storage, "first".toByteArray(), lastSyncedAt = 100L)
        storage.writeBinding(OFFLINE_ID, OfflineSkinBinding.Online(OWNER_ID))
        storage.writeBinding(OTHER_OFFLINE_ID, OfflineSkinBinding.Online(OTHER_OWNER_ID))

        val prepared = storage.prepareOnlineGeneration(OWNER_ID, 200L, emptyMap())
        storage.commitOnlineGeneration(prepared, storage.onlineBindingsForOwner(OWNER_ID))

        assertNull(storage.readActiveOnlineEntry(OWNER_ID))
        assertEquals(OfflineSkinBinding.Empty, storage.readBinding(OFFLINE_ID))
        assertEquals(
            OfflineSkinBinding.Online(OTHER_OWNER_ID),
            storage.readBinding(OTHER_OFFLINE_ID)
        )
        assertEquals(200L, storage.onlineLastSyncedAt(OWNER_ID))
    }

    @Test
    fun defaultSkinModelsRoundtripAndDegrade() {
        val storage = storage()
        assertTrue(storage.readDefaultSkinModels().isEmpty())

        storage.writeDefaultSkinModels(
            mapOf("alex" to WardrobeModel.SLIM, "steve" to WardrobeModel.CLASSIC)
        )
        assertEquals(
            mapOf("alex" to WardrobeModel.SLIM, "steve" to WardrobeModel.CLASSIC),
            storage.readDefaultSkinModels()
        )

        // NONE 值不落盘
        storage.writeDefaultSkinModels(mapOf("alex" to WardrobeModel.NONE))
        assertTrue(storage.readDefaultSkinModels().isEmpty())

        // 损坏文件降级为空表
        File(storage.root, "default_models.json").writeText("not json")
        assertTrue(storage.readDefaultSkinModels().isEmpty())
    }

    @Test
    fun defaultBindingRoundtrip() {
        val storage = storage()
        storage.writeBinding(OFFLINE_ID, OfflineSkinBinding.Default("alex"))
        assertEquals(OfflineSkinBinding.Default("alex"), storage.readBinding(OFFLINE_ID))
    }

    @Test
    fun corruptedFilesAreRemovedOnRead() {
        val storage = storage()
        // 库条目损坏：读取时移除整个条目目录
        val entry = storage.createLibraryEntry(
            "skin".toByteArray(),
            WardrobeSkinConfig(WardrobeModel.CLASSIC, WardrobeGroup.LIBRARY)
        )
        File(File(storage.libraryRoot, entry.sha256), "config.json").writeText("not json")
        assertNull(storage.readLibraryEntry(entry.sha256))
        assertFalse(File(storage.libraryRoot, entry.sha256).exists())

        // 离线绑定损坏：读取时移除文件并降级为 Empty
        val bindingFile = File(storage.bindingsRoot.apply { mkdirs() }, "$OFFLINE_ID.json")
        bindingFile.writeText("not json")
        assertEquals(OfflineSkinBinding.Empty, storage.readBinding(OFFLINE_ID))
        assertFalse(bindingFile.isFile)

        // 在线快照指针损坏：读取时移除指针与全部代目
        commitActive(storage, "first".toByteArray(), lastSyncedAt = 100L)
        val pointerFile = File(File(storage.onlineRoot, OWNER_ID), "current.json")
        pointerFile.writeText("not json")
        assertNull(storage.readActiveOnlineEntry(OWNER_ID))
        assertFalse(pointerFile.isFile)

        // 在线条目损坏：同样移除整个快照
        commitActive(storage, "second".toByteArray(), lastSyncedAt = 200L)
        val generation = checkNotNull(
            File(File(storage.onlineRoot, OWNER_ID), "generations").listFiles()?.firstOrNull()
        )
        File(File(generation, "active"), "config.json").writeText("not json")
        assertNull(storage.readActiveOnlineEntry(OWNER_ID))
        assertFalse(pointerFile.isFile)
    }

    @Test
    fun cleanupStagingRemovesLeftoverDirectories() {
        val storage = storage()
        val incoming = File(File(storage.onlineRoot, ".incoming"), "owner-1")
        assertTrue(incoming.mkdirs())
        val importStaging = File(storage.libraryRoot.apply { mkdirs() }, ".import-tmp")
        assertTrue(importStaging.mkdirs())

        storage.cleanupStaging()

        assertFalse(incoming.parentFile.exists())
        assertFalse(importStaging.exists())
    }

    private fun storage(): AccountSkinStorage {
        val root = temporaryFolder.newFolder()
        return AccountSkinStorage(
            rootProvider = { root },
            legacyRootProvider = { File(root, "legacy") }
        )
    }

    private fun commitActive(
        storage: AccountSkinStorage,
        bytes: ByteArray,
        lastSyncedAt: Long,
        model: WardrobeModel = WardrobeModel.CLASSIC
    ) {
        val prepared = storage.prepareOnlineGeneration(OWNER_ID, lastSyncedAt, emptyMap())
        try {
            storage.writeOnlineEntry(
                prepared,
                config(bytes, model),
                bytes
            )
            storage.commitOnlineGeneration(prepared, emptyMap())
        } finally {
            storage.discardOnlineGeneration(prepared)
        }
    }

    private fun config(
        bytes: ByteArray,
        model: WardrobeModel = WardrobeModel.CLASSIC
    ) = OnlineSkinConfig(
        url = "https://example.test/skin.png",
        hash = rawPngSha256(bytes),
        model = model,
        hd = false,
        active = true
    )

    private companion object {
        const val OWNER_ID = "owner"
        const val OTHER_OWNER_ID = "other-owner"
        const val OFFLINE_ID = "offline"
        const val OTHER_OFFLINE_ID = "other-offline"
    }
}
