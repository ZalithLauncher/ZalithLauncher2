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

package com.movtery.zalithlauncher.database

import com.movtery.zalithlauncher.game.account.AccountType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConvertersTest {
    private val converters = Converters()

    @Test
    fun `account types round trip through raw values`() {
        val types = listOf(
            AccountType.Microsoft,
            AccountType.Local,
            AccountType.Auth("Custom"),
            //服务器名恰好与内置类型同名时，不得被识别为内置类型
            AccountType.Auth("Microsoft"),
            AccountType.Auth("Local")
        )
        types.forEach { type ->
            assertEquals(type, converters.toAccountType(converters.fromAccountType(type)))
        }
    }

    @Test
    fun `null type converts to null in both directions`() {
        assertNull(converters.fromAccountType(null))
        assertNull(converters.toAccountType(null))
    }
}
