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

import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class AccountCapeSortTest {

    @Test
    fun knownAliasesFollowOfficialChronology() {
        val sorted = sortOnlineCapes(
            listOf(
                cape("b", "Home"),
                cape("a", "Migrator"),
                cape("c", "Vanilla")
            )
        )
        // 由新到旧：Home(2025) > Vanilla(2022) > Migrator(2021)
        assertEquals(listOf("Home", "Vanilla", "Migrator"), sorted.map { it.alias })
    }

    @Test
    fun unknownAliasesAppendInFirstSeenOrder() {
        val sorted = sortOnlineCapes(
            listOf(
                cape("x1", "Future Cape B"),
                cape("a", "Home"),
                cape("x2", "Future Cape A")
            )
        )
        assertEquals(listOf("Home", "Future Cape B", "Future Cape A"), sorted.map { it.alias })
    }

    private fun cape(id: String, alias: String) = OwnedOnlineCape(
        id = id,
        alias = alias,
        hash = "0".repeat(64),
        textureFile = File("$id.png"),
        hd = false,
        owners = listOf(Account(uniqueUUID = id, accountType = AccountType.MICROSOFT.tag))
    )
}
