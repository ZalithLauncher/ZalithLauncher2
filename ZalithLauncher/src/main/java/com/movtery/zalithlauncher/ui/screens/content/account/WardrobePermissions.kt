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
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount

/**
 * 判断账号能否应用指定槽位
 */
fun canApplyWardrobeSlot(account: Account, slot: WardrobeSlot): Boolean {
    // 当前皮肤已经生效，无需重复应用
    if (slot.inUse) return false

    if (slot.id == WARDROBE_EMPTY_SLOT_ID) {
        return account.isLocalAccount() || account.isMicrosoftAccount()
    }

    // 离线账号只修改本地绑定
    if (account.isLocalAccount()) return true
    // 认证服务器账号不支持使用衣橱
    if (!account.isMicrosoftAccount()) return false

    // 微软账号上传即应用，但官方接口不支持高清皮肤
    return !slot.hd
}