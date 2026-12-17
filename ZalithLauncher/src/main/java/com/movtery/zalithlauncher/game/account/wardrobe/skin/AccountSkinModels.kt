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

import com.movtery.zalithlauncher.game.account.Account
import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 已解析的账号皮肤 */
data class ResolvedAccountSkin(
    /** 皮肤 PNG 数据 */
    val bytes: ByteArray,
    val model: SkinModelType,
    val hash: String,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ResolvedAccountSkin

        if (!bytes.contentEquals(other.bytes)) return false
        if (model != other.model) return false
        if (hash != other.hash) return false

        return true
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + model.hashCode()
        result = 31 * result + hash.hashCode()
        return result
    }
}

/** 账号当前使用皮肤的标识 */
sealed interface AccountSkinUsage {
    /** 未使用皮肤，或原绑定已无法解析 */
    data object Empty : AccountSkinUsage

    /** 使用共享衣橱条目 */
    data class Library(
        val hash: String
    ) : AccountSkinUsage

    /** 使用官方默认皮肤槽位 */
    data class Default(
        /** 官方角色 ID */
        val skinId: String
    ) : AccountSkinUsage

    /** 使用某个账号当前的在线皮肤 */
    data class Online(
        /** 在线皮肤所属账号的 UUID */
        val ownerAccountUniqueUUID: String,
        val hash: String,
        /** 是否应归入内置默认槽，而非在线条目槽 */
        val isDefault: Boolean
    ) : AccountSkinUsage
}

/** 离线账号持久化的皮肤引用 */
@Serializable
sealed interface OfflineSkinBinding {
    /** 未绑定皮肤 */
    @Serializable
    @SerialName("empty")
    data object Empty : OfflineSkinBinding

    /** 引用共享衣橱中的皮肤 */
    @Serializable
    @SerialName("library")
    data class Library(
        /** 衣橱条目的 PNG SHA-256 */
        @SerialName("hash")
        val hash: String
    ) : OfflineSkinBinding

    /** 引用官方默认皮肤槽位 */
    @Serializable
    @SerialName("default")
    data class Default(
        /** 官方角色 ID */
        @SerialName("skinId")
        val skinId: String
    ) : OfflineSkinBinding

    /** 通过所属账号引用其当前在线皮肤 */
    @Serializable
    @SerialName("online")
    data class Online(
        /** 在线皮肤所属账号的 UUID */
        @SerialName("ownerAccountUniqueUUID")
        val ownerAccountUniqueUUID: String
    ) : OfflineSkinBinding
}

/** 账号当前在线皮肤的本地元数据 */
@Serializable
data class OnlineSkinConfig(
    /** 远端 PNG 下载地址 */
    @SerialName("url")
    val url: String,
    @SerialName("hash")
    val hash: String,
    @SerialName("model")
    val model: WardrobeModel,
    /** 是否为宽度超过 64 像素的高清皮肤 */
    @SerialName("hd")
    val hd: Boolean,
    /** 是否为远端账号当前启用的皮肤 */
    @SerialName("active")
    val active: Boolean,
    /** 所属快照最近成功同步的毫秒时间戳 */
    @SerialName("lastSyncedAt")
    val lastSyncedAt: Long
)

/** 某账号在线快照中的一个皮肤条目及其本地 PNG 文件 */
data class OnlineSkinEntry(
    val config: OnlineSkinConfig,
    val skinFile: File
)

/** 将在线皮肤条目与其所属账号对象关联 */
data class OwnedOnlineSkin(
    /** 条目所属账号 */
    val owner: Account,
    val entry: OnlineSkinEntry
)

/** 单次账号在线皮肤同步的结果 */
data class AccountSkinSyncResult(
    /** 本次同步写入的 ACTIVE 条目数，固定为 0 或 1；跳过时为 0。 */
    val entryCount: Int = 0,
    /** 本地快照是否包含远端当前启用的皮肤；无远端皮肤时也为 true。 */
    val activeSkinSynchronized: Boolean = false
)
