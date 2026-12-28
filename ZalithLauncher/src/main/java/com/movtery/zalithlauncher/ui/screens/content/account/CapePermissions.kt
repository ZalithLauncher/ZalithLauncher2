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
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.wardrobe.cape.DefaultCapeAliasOrder

/**
 * 判断账号能否应用指定披风槽位
 */
fun canApplyWardrobeCape(account: Account, slot: WardrobeCapeSlot): Boolean {
    if (slot.inUse) return false

    if (slot.id == WARDROBE_EMPTY_CAPE_SLOT_ID) {
        return account.isLocalAccount() || account.isMicrosoftAccount()
    }

    // 离线账号只修改本地绑定
    if (account.isLocalAccount()) return true
    // 认证服务器账号不支持使用披风柜
    if (!account.isMicrosoftAccount()) return false

    // 微软账号只能把远端 ACTIVE 切换到自己持有的披风
    return slot.ownedByCurrent
}

/** 披风槽排序 */
internal fun sortWardrobeCapeSlots(slots: List<WardrobeCapeSlot>, account: Account?): List<WardrobeCapeSlot> {
    return slots.sortedWith(
        compareBy(
            // 可选槽位优先
            { slot -> if (capeSlotApplicable(slot, account)) 0 else 1 },
            // 官方编年序
            { slot -> capeAliasIndex(slot) }
        )
    )
}

/** 认证披风槽排序 */
internal fun sortWardrobeAuthCapeSlots(slots: List<WardrobeCapeSlot>): List<WardrobeCapeSlot> {
    return slots.sortedWith(
        compareBy(
            // 服务器名在前
            { it.serverName ?: "" },
            // 按属主用户名
            { it.ownerName ?: "" }
        )
    )
}

private fun capeSlotApplicable(slot: WardrobeCapeSlot, account: Account?): Boolean {
    if (slot.id == WARDROBE_EMPTY_CAPE_SLOT_ID) return true
    if (account == null) return false
    if (account.isLocalAccount()) return true
    if (!account.isMicrosoftAccount()) return false
    return slot.ownedByCurrent
}

private fun capeAliasIndex(slot: WardrobeCapeSlot): Int {
    if (slot.id == WARDROBE_EMPTY_CAPE_SLOT_ID) return -1
    return DefaultCapeAliasOrder.indexOf(slot.alias).let { if (it < 0) Int.MAX_VALUE else it }
}
