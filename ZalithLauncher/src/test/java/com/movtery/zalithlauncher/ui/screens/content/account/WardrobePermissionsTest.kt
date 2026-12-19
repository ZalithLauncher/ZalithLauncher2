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
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.content.account

import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountType
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinModelType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WardrobePermissionsTest {
    private val local = Account(uniqueUUID = "local", accountType = AccountType.Local)
    private val microsoft = Account(uniqueUUID = "ms", accountType = AccountType.Microsoft)
    private val external = Account(uniqueUUID = "external", accountType = AccountType.Auth("Custom"))

    @Test
    fun `offline account can apply every source including HD`() {
        WardrobeGroup.entries.forEach { group ->
            assertTrue(canApplyWardrobeSlot(local, slot(group = group, hd = true, ownerAccountId = "other")))
        }
    }

    @Test
    fun `microsoft account can apply any non-HD slot`() {
        WardrobeGroup.entries.forEach { group ->
            assertTrue(canApplyWardrobeSlot(microsoft, slot(group = group, ownerAccountId = "other")))
            assertTrue(canApplyWardrobeSlot(microsoft, slot(group = group, ownerAccountId = "ms")))
            assertFalse(canApplyWardrobeSlot(microsoft, slot(group = group, hd = true)))
        }
    }

    @Test
    fun `empty slot is available only to supported account types`() {
        assertTrue(canApplyWardrobeSlot(local, slot(id = WARDROBE_EMPTY_SLOT_ID)))
        assertTrue(canApplyWardrobeSlot(microsoft, slot(id = WARDROBE_EMPTY_SLOT_ID)))
        assertFalse(canApplyWardrobeSlot(external, slot(id = WARDROBE_EMPTY_SLOT_ID)))
    }

    @Test
    fun `in-use and external account slots are always rejected`() {
        assertFalse(canApplyWardrobeSlot(local, slot(group = WardrobeGroup.DEFAULT, inUse = true)))
        assertFalse(canApplyWardrobeSlot(external, slot(group = WardrobeGroup.DEFAULT)))
    }

    private fun slot(
        id: String = "slot",
        group: WardrobeGroup = WardrobeGroup.DEFAULT,
        hd: Boolean = false,
        inUse: Boolean = false,
        ownerAccountId: String? = null
    ) = WardrobeSlot(
        id = id,
        sha256 = "hash",
        model = SkinModelType.STEVE,
        group = group,
        hd = hd,
        inUse = inUse,
        ownerAccountId = ownerAccountId
    )
}
