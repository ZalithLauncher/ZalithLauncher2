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

import androidx.room.TypeConverter
import com.movtery.zalithlauncher.game.account.AccountType
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinModelType

private const val AUTH_TYPE_PREFIX = "auth:"

class Converters {
    @TypeConverter
    fun fromSkinModelType(type: SkinModelType): String = type.name

    @TypeConverter
    fun toSkinModelType(value: String): SkinModelType =
        enumValueOf(value)

    @TypeConverter
    fun fromAccountType(type: AccountType?): String? = when (type) {
        null -> null
        AccountType.Microsoft, AccountType.Local -> type.tag
        is AccountType.Auth -> "$AUTH_TYPE_PREFIX${type.serverName}"
    }

    @TypeConverter
    fun toAccountType(value: String?): AccountType? = when {
        value == null -> null
        value == AccountType.Microsoft.tag -> AccountType.Microsoft
        value == AccountType.Local.tag -> AccountType.Local
        value.startsWith(AUTH_TYPE_PREFIX) -> AccountType.Auth(value.removePrefix(AUTH_TYPE_PREFIX))
        else -> error("Unknown account type value: $value")
    }
}