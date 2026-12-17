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
import org.junit.Assert.assertEquals
import org.junit.Test

class WardrobeCapeSortTest {
    private val microsoft = Account(uniqueUUID = "ms", accountType = AccountType.MICROSOFT.tag)
    private val local = Account(uniqueUUID = "local", accountType = AccountType.LOCAL.tag)

    @Test
    fun `empty slot stays first and applicable capes lead in chronology`() {
        val slots = sortWardrobeCapeSlots(
            listOf(
                slot("u1", "Home", ownedByCurrent = false),
                slot(WARDROBE_EMPTY_CAPE_SLOT_ID, ""),
                slot("o1", "Vanilla", ownedByCurrent = true),
                slot("u2", "Migrator", ownedByCurrent = false),
                slot("o2", "Home", ownedByCurrent = true)
            ),
            microsoft
        )
        assertEquals(
            listOf(
                WARDROBE_EMPTY_CAPE_SLOT_ID,
                "o2", // Home(2025) 在编年序最新
                "o1", // Vanilla(2022)
                "u1", // 不可选层同样由新到旧：Home > Migrator
                "u2"
            ),
            slots.map { it.id }
        )
    }

    @Test
    fun `offline account keeps pure chronology with unknown aliases last`() {
        val slots = sortWardrobeCapeSlots(
            listOf(
                slot("x1", "Future Cape B"),
                slot("a", "Home"),
                slot(WARDROBE_EMPTY_CAPE_SLOT_ID, ""),
                slot("b", "Migrator"),
                slot("x2", "Future Cape A")
            ),
            local
        )
        assertEquals(
            listOf(
                WARDROBE_EMPTY_CAPE_SLOT_ID,
                "a", // Home(2025) 在编年序最新
                "b", // Migrator(2021)
                "x1", // 未知别名按首见顺序排最后
                "x2"
            ),
            slots.map { it.id }
        )
    }

    @Test
    fun `auth capes sort by server name then owner username`() {
        val slots = sortWardrobeAuthCapeSlots(
            listOf(
                slot("auth:b", ownerName = "bob", serverName = "Server B"),
                slot("auth:a2", ownerName = "alice", serverName = "Server A"),
                slot("auth:a1", ownerName = "zed", serverName = "Server A")
            )
        )
        assertEquals(listOf("auth:a2", "auth:a1", "auth:b"), slots.map { it.id })
    }

    private fun slot(
        id: String,
        alias: String = "",
        ownedByCurrent: Boolean = false,
        ownerName: String? = null,
        serverName: String? = null
    ) = WardrobeCapeSlot(
        id = id,
        alias = alias,
        hash = "hash",
        textureFile = null,
        ownedByCurrent = ownedByCurrent,
        inUse = false,
        ownerName = ownerName,
        serverName = serverName
    )
}
