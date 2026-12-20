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
import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 已解析的披风
 * @param id 披风的 id
 * @param alias 可展示的别名
 * @param bytes 纹理字节
 * @param hash 内容 hash
 */
data class ResolvedAccountCape(
    val id: String,
    val alias: String,
    val bytes: ByteArray,
    val hash: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as ResolvedAccountCape

        if (id != other.id) return false
        if (alias != other.alias) return false
        if (!bytes.contentEquals(other.bytes)) return false
        if (hash != other.hash) return false

        return true
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + alias.hashCode()
        result = 31 * result + bytes.contentHashCode()
        result = 31 * result + hash.hashCode()
        return result
    }

}

/** 账号当前使用披风的标识 */
sealed interface AccountCapeUsage {
    /** 未使用披风，或原绑定已无法解析 */
    data object Empty : AccountCapeUsage
    /** 使用指定 id 的披风 */
    data class Cape(val id: String) : AccountCapeUsage
}

/** 离线账号持久化的披风引用 */
@Serializable
sealed interface OfflineCapeBinding {
    /** 未绑定披风 */
    @Serializable
    @SerialName("empty")
    data object Empty : OfflineCapeBinding

    /** 按披风 id 引用，纹理哈希跟随属主快照更新 */
    @Serializable
    @SerialName("cape")
    data class Cape(
        @SerialName("id")
        val id: String
    ) : OfflineCapeBinding
}

/** 在线快照中的一个披风条目 */
@Serializable
data class OnlineCapeEntry(
    @SerialName("id")
    val id: String,
    @SerialName("alias")
    val alias: String,
    /** 远端纹理下载地址；仅用于减少下载，内容哈希始终为权威 */
    @SerialName("url")
    val url: String,
    /** 纹理 PNG 的 SHA-256；官方更新纹理时哈希随之变化 */
    @SerialName("hash")
    val hash: String,
    /** 是否为远端账号当前启用的披风 */
    @SerialName("active")
    val active: Boolean,
    /** 是否为宽度超过 64 像素的高清披风 */
    @SerialName("hd")
    val hd: Boolean = false
)

/** 某微软账号的披风清单快照 */
@Serializable
data class OnlineCapeSnapshot(
    @SerialName("capes")
    val capes: List<OnlineCapeEntry> = emptyList(),
    /** 最近成功同步的毫秒时间戳 */
    @SerialName("lastSyncedAt")
    val lastSyncedAt: Long = 0L,
    /** URL 到内容哈希的缓存索引，供后续同步复用已下载纹理 */
    @SerialName("urlHashes")
    val urlHashes: Map<String, String> = emptyMap()
)

/** 合并去重后的披风条目及其属主账号 */
data class OwnedOnlineCape(
    val id: String,
    val alias: String,
    /** 纹理内容哈希 */
    val hash: String,
    /** 内容寻址的纹理文件 */
    val textureFile: File,
    /** 是否为高清披风 */
    val hd: Boolean,
    /** 持有该披风的账号，按用户名与 UUID 稳定排序 */
    val owners: List<Account>
)

/** 认证服务器账号的当前披风及其属主 */
data class OwnedAuthCape(
    /** auth: 前缀 + 内容哈希 */
    val id: String,
    /** 纹理内容哈希 */
    val hash: String,
    /** 内容寻址的纹理文件 */
    val textureFile: File,
    /** 是否为高清披风 */
    val hd: Boolean,
    /** 披风属主 */
    val owner: Account
)

/** 单次披风同步的结果 */
data class AccountCapeSyncResult(
    /** 本次快照的披风条目数 */
    val entryCount: Int
)

internal fun sortOnlineCapes(capes: List<OwnedOnlineCape>): List<OwnedOnlineCape> {
    return capes.sortedBy { cape ->
        DefaultCapeAliasOrder.indexOf(cape.alias).let {
            if (it < 0) Int.MAX_VALUE else it
        }
    }
}