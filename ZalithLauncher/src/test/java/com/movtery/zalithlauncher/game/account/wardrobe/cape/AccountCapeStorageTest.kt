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

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class AccountCapeStorageTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun snapshotRoundtripVerifiesTextureContent() {
        val storage = storage()
        val bytes = "cape".toByteArray()
        val hash = storage.writeTextureIfMissing(bytes)
        val entry = OnlineCapeEntry(
            id = "id1",
            alias = "Home",
            url = "https://example.test/cape.png",
            hash = hash,
            active = true
        )
        storage.writeOnlineSnapshot(
            OWNER_ID,
            OnlineCapeSnapshot(
                capes = listOf(entry),
                lastSyncedAt = 100L,
                urlHashes = mapOf(entry.url to hash)
            )
        )

        val snapshot = checkNotNull(storage.readOnlineSnapshot(OWNER_ID))
        assertEquals(listOf(entry), snapshot.capes)
        assertEquals(100L, snapshot.lastSyncedAt)
        assertEquals(mapOf(entry.url to hash), snapshot.urlHashes)
        assertArrayEquals(bytes, storage.readTexture(hash))
    }

    @Test
    fun publishRequiresTexturePresent() {
        val storage = storage()
        val missing = "0".repeat(64)
        assertThrows(IOException::class.java) {
            storage.writeOnlineSnapshot(
                OWNER_ID,
                OnlineCapeSnapshot(
                    capes = listOf(OnlineCapeEntry("id1", "Home", "u", missing, true))
                )
            )
        }
    }

    @Test
    fun corruptedSnapshotAndBindingDegradeToEmpty() {
        val storage = storage()
        storage.onlineRoot.mkdirs()
        val snapshotFile = File(storage.onlineRoot, "$OWNER_ID.json")
        snapshotFile.writeText("not json")
        assertNull(storage.readOnlineSnapshot(OWNER_ID))
        // 损坏的快照文件在读取时被移除
        assertFalse(snapshotFile.isFile)

        storage.bindingsRoot.mkdirs()
        val bindingFile = File(storage.bindingsRoot, "$OFFLINE_ID.json")
        bindingFile.writeText("not json")
        assertEquals(OfflineCapeBinding.Empty, storage.readBinding(OFFLINE_ID))
        assertFalse(bindingFile.isFile)
    }

    @Test
    fun orphanTexturesAreRecycledAndAccountFilesDeleted() {
        val storage = storage()
        val keep = storage.writeTextureIfMissing("keep".toByteArray())
        val orphan = storage.writeTextureIfMissing("orphan".toByteArray())
        storage.writeOnlineSnapshot(
            OWNER_ID,
            OnlineCapeSnapshot(listOf(OnlineCapeEntry("id1", "Home", "u", keep, true)))
        )
        storage.writeBinding(OFFLINE_ID, OfflineCapeBinding.Cape("id1"))

        storage.recycleOrphanTextures()
        assertTrue(storage.hasTexture(keep))
        assertFalse(storage.hasTexture(orphan))

        storage.deleteAccountFiles(OWNER_ID)
        assertNull(storage.readOnlineSnapshot(OWNER_ID))
        storage.deleteAccountFiles(OFFLINE_ID)
        assertEquals(OfflineCapeBinding.Empty, storage.readBinding(OFFLINE_ID))
    }

    @Test
    fun capeBindingsForIdMatchesOnlyThatId() {
        val storage = storage()
        storage.writeBinding(OFFLINE_ID, OfflineCapeBinding.Cape("a"))
        storage.writeBinding(OTHER_OFFLINE_ID, OfflineCapeBinding.Cape("b"))

        val resets = storage.capeBindingsForId("a")
        assertEquals(mapOf(OFFLINE_ID to OfflineCapeBinding.Empty), resets)
    }

    @Test
    fun authSnapshotRoundtrip() {
        val storage = storage()
        val bytes = "auth-cape".toByteArray()
        val hash = storage.writeTextureIfMissing(bytes)
        val entry = OnlineCapeEntry(
            id = "auth:$hash",
            alias = "",
            url = "https://auth.example.test/cape.png",
            hash = hash,
            active = true
        )
        storage.writeAuthSnapshot(
            OWNER_ID,
            OnlineCapeSnapshot(
                capes = listOf(entry),
                lastSyncedAt = 200L,
                urlHashes = mapOf(entry.url to hash)
            )
        )

        val snapshot = checkNotNull(storage.readAuthSnapshot(OWNER_ID))
        assertEquals(listOf(entry), snapshot.capes)
        assertEquals(listOf(OWNER_ID), storage.authOwnerIds())
        assertNull(storage.readOnlineSnapshot(OWNER_ID))
    }

    @Test
    fun orphanRecycleCountsAuthReferencesAndDeleteRemovesAuthSnapshot() {
        val storage = storage()
        val authOnly = storage.writeTextureIfMissing("auth".toByteArray())
        val orphan = storage.writeTextureIfMissing("orphan".toByteArray())
        storage.writeAuthSnapshot(
            OWNER_ID,
            OnlineCapeSnapshot(listOf(OnlineCapeEntry("auth:$authOnly", "", "u", authOnly, true)))
        )

        storage.recycleOrphanTextures()
        assertTrue(storage.hasTexture(authOnly))
        assertFalse(storage.hasTexture(orphan))

        storage.deleteAccountFiles(OWNER_ID)
        assertNull(storage.readAuthSnapshot(OWNER_ID))
        storage.recycleOrphanTextures()
        assertFalse(storage.hasTexture(authOnly))
    }

    private fun storage(): AccountCapeStorage {
        val root = temporaryFolder.newFolder()
        return AccountCapeStorage(rootProvider = { root })
    }

    private companion object {
        const val OWNER_ID = "owner"
        const val OFFLINE_ID = "offline"
        const val OTHER_OFFLINE_ID = "other-offline"
    }
}
