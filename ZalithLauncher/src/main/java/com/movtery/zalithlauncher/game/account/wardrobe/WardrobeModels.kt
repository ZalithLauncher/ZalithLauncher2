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

package com.movtery.zalithlauncher.game.account.wardrobe

import com.movtery.zalithlauncher.game.account.Account
import java.io.File
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 衣橱配置中持久化的手臂模型。 */
@Serializable
enum class WardrobeModel {
    /** 粗臂模型。 */
    @SerialName("classic") CLASSIC,

    /** 细臂模型。 */
    @SerialName("slim") SLIM,

    /** 尚未指定模型，不表示无皮肤。 */
    @SerialName("none") NONE
}

/** 衣橱条目的业务分组。 */
@Serializable
enum class WardrobeGroup {
    /** 用户导入的共享衣橱皮肤。 */
    @SerialName("library") LIBRARY,

    /** 内置默认皮肤。 */
    @SerialName("default") DEFAULT
}

/** 衣橱条目的持久化配置。 */
@Serializable
data class WardrobeSkinConfig(
    @SerialName("model")
    val model: WardrobeModel,
    @SerialName("group")
    val group: WardrobeGroup,
    /** 是否为宽度超过 64 像素的 HD 皮肤。 */
    @SerialName("hd")
    val hd: Boolean = false,
    /** 最近应用该衣橱条目的毫秒时间戳；尚未记录时为 0。 */
    @SerialName("lastUsedAt")
    val lastUsedAt: Long = 0L
)

/** 以 PNG SHA-256 为标识的衣橱条目。 */
data class WardrobeEntry(
    val sha256: String,
    val config: WardrobeSkinConfig,
    /** 本地 PNG 文件；没有独立磁盘文件时为 null。 */
    val skinFile: File?,
    /** 持久化配置文件；未关联磁盘配置时为 null。 */
    val configFile: File?,
    /** 加入衣橱的毫秒时间戳，用于排序。 */
    val addedAt: Long,
    /** 匹配内置默认皮肤时的默认 ID；普通衣橱皮肤为 null。 */
    val defaultSkinId: String? = null
)

/** 导入皮肤后是新增条目还是复用已有内容。 */
enum class WardrobeImportType {
    /** 新导入到共享衣橱。 */
    IMPORTED,

    /** 内容已存在于共享衣橱。 */
    EXISTING_LIBRARY,

    /** 内容按内置默认皮肤处理。 */
    EXISTING_DEFAULT
}

/** 皮肤导入结果及其条目来源。 */
data class WardrobeImportResult(
    /** 新导入或匹配到的已有条目。 */
    val entry: WardrobeEntry,
    val type: WardrobeImportType
)

/** 皮肤应用及本地镜像同步的状态。 */
enum class WardrobeApplyStatus {
    /** 皮肤已应用，相关本地状态已更新。 */
    APPLIED,

    /** 远端已应用，但本地在线快照尚未同步确认。 */
    REMOTE_APPLIED_LOCAL_SYNC_PENDING
}

/** 皮肤应用结果，远端成功与本地同步失败可同时存在。 */
data class WardrobeApplyResult(
    val status: WardrobeApplyStatus,
    /** 非致命或本地同步阶段的错误；无附加错误时为 null。 */
    val error: Throwable? = null
)

/** 删除衣橱条目前的影响范围。 */
data class WardrobeDeletionPlan(
    val entry: WardrobeEntry,
    /** 仍绑定该皮肤、删除前需要重置的离线账号。 */
    val accounts: List<Account>
)

/** 单个账号相关操作的失败信息。 */
data class WardrobeAccountFailure(
    val account: Account,
    val error: Throwable
)

/** 删除皮肤后的账号解绑与磁盘删除结果。 */
data class WardrobeDeleteResult(
    /** 未能解除绑定的账号及对应错误。 */
    val failedAccounts: List<WardrobeAccountFailure>,
    /** 衣橱磁盘条目是否已删除，与账号解绑结果分开记录。 */
    val libraryDeleted: Boolean,
    /** 删除过程的整体错误；无整体错误时为 null。 */
    val error: Throwable? = null
)

/** 导入或替换后的 PNG 哈希已被其他衣橱条目占用时抛出。 */
class WardrobeHashCollisionException(
    /** 已占用相同哈希的条目。 */
    val existingEntry: WardrobeEntry
) : IllegalStateException("Skin hash already exists: ${existingEntry.sha256}")

/** 将持久化模型转换为界面和渲染使用的模型。 */
fun WardrobeModel.toSkinModelType(): SkinModelType = when (this) {
    WardrobeModel.CLASSIC -> SkinModelType.STEVE
    WardrobeModel.SLIM -> SkinModelType.ALEX
    WardrobeModel.NONE -> SkinModelType.NONE
}

/** 将界面和渲染模型转换为可持久化的衣橱模型。 */
fun SkinModelType.toWardrobeModel(): WardrobeModel = when (this) {
    SkinModelType.STEVE -> WardrobeModel.CLASSIC
    SkinModelType.ALEX -> WardrobeModel.SLIM
    SkinModelType.NONE -> WardrobeModel.NONE
}

/** 按最近使用时间优先、加入时间次之的倒序排列衣橱条目。 */
internal fun sortWardrobeLibrary(entries: List<WardrobeEntry>): List<WardrobeEntry> = entries.sortedWith(
    compareByDescending<WardrobeEntry> { it.config.lastUsedAt }.thenByDescending { it.addedAt }
)
