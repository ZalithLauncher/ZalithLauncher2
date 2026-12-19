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

import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapePermissionsTest {
    private val local = Account(uniqueUUID = "local", accountType = AccountType.Local)
    private val microsoft = Account(uniqueUUID = "ms", accountType = AccountType.Microsoft)
    private val external = Account(uniqueUUID = "external", accountType = AccountType.Auth("Custom"))

    @Test
    fun `offline account can apply every cape slot`() {
        assertTrue(canApplyWardrobeCape(local, slot(ownedByCurrent = false)))
        assertTrue(canApplyWardrobeCape(local, slot(id = WARDROBE_EMPTY_CAPE_SLOT_ID)))
    }

    @Test
    fun `microsoft account can apply only owned capes`() {
        assertTrue(canApplyWardrobeCape(microsoft, slot(ownedByCurrent = true)))
        assertFalse(canApplyWardrobeCape(microsoft, slot(ownedByCurrent = false)))
        assertTrue(canApplyWardrobeCape(microsoft, slot(id = WARDROBE_EMPTY_CAPE_SLOT_ID)))
    }

    @Test
    fun `in-use and external account cape slots are always rejected`() {
        assertFalse(canApplyWardrobeCape(local, slot(inUse = true)))
        assertFalse(canApplyWardrobeCape(external, slot(ownedByCurrent = true)))
    }

    private fun slot(
        id: String = "cape-id",
        ownedByCurrent: Boolean = false,
        inUse: Boolean = false
    ) = WardrobeCapeSlot(
        id = id,
        alias = "alias",
        hash = "hash",
        textureFile = null,
        ownedByCurrent = ownedByCurrent,
        inUse = inUse
    )
}
