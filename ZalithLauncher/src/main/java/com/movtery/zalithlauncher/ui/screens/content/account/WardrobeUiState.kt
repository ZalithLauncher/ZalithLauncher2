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
import com.movtery.zalithlauncher.game.account.AccountType
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinModelType
import java.io.File

/** 清除账号皮肤绑定的虚拟槽位 ID。 */
const val WARDROBE_EMPTY_SLOT_ID = "empty"

/** 清除账号披风绑定的虚拟槽位 ID。 */
const val WARDROBE_EMPTY_CAPE_SLOT_ID = "cape_empty"

/** 衣橱界面的展示分区。 */
enum class WardrobeCabinet {
    /** 皮肤柜 */
    SKIN,
    /** 披风柜 */
    CAPE
}

/** 衣橱界面的皮肤分区。 */
enum class WardrobeGroup {
    /** 本地衣橱区，包含用户导入皮肤及清除皮肤槽。 */
    LIBRARY,

    /** 内置默认皮肤区。 */
    DEFAULT,

    /** 账号在线皮肤快照区。 */
    ONLINE
}

/** 界面中可选择、预览和应用的皮肤槽位。 */
data class WardrobeSlot(
    /** 界面唯一 ID；空槽、默认槽和在线槽使用不同前缀。 */
    val id: String,
    /** 皮肤 PNG 的 SHA-256；空槽使用占位资源的哈希。 */
    val sha256: String,
    val model: SkinModelType,
    val group: WardrobeGroup,
    /** 磁盘 PNG 文件；仅使用内置资源的槽位为 null。 */
    val file: File? = null,
    /** 内置 assets 资源路径；磁盘或在线条目为 null。 */
    val assetPath: String? = null,
    /** 默认皮肤或在线条目的展示名；无特定名称时为 null。 */
    val displayName: String? = null,
    /** 在线条目所属账号的 UUID；非在线槽为 null，不一定等于当前账号。 */
    val ownerAccountId: String? = null,
    /** 在线条目所属账号的显示名；非在线槽为 null。 */
    val ownerName: String? = null,
    /** 在线条目所属账号的类型；非在线槽为 null。 */
    val ownerAccountType: AccountType? = null,
    /** 是否为宽度超过 64 像素的 HD 皮肤。 */
    val hd: Boolean = false,
    /** 是否为当前账号正在使用的槽位。 */
    val inUse: Boolean = false
)

/** 披风柜中可选择、预览和应用的披风槽位。 */
data class WardrobeCapeSlot(
    /** 披风 id */
    val id: String,
    /** 官方别名原文，本地化名缺失时直接展示；认证披风无官方别名，为空串 */
    val alias: String,
    /** 纹理内容哈希；空披风槽为空串 */
    val hash: String,
    /** 内容寻址的纹理文件；空披风槽为 null，渲染无披风模型 */
    val textureFile: File?,
    /** 当前账号是否持有该披风；微软账号仅可应用自己持有的披风 */
    val ownedByCurrent: Boolean = false,
    /** 是否为当前账号正在使用的披风 */
    val inUse: Boolean = false,
    /** 是否为宽度超过 64 像素的高清披风 */
    val hd: Boolean = false,
    /** 属主用户名；仅认证披风携带，微软披风为 null */
    val ownerName: String? = null,
    /** 认证披风所属服务器名；微软披风为 null */
    val serverName: String? = null
)

/**
 * 当前选中槽位或账号实际皮肤的预览数据。
 * 三种图像来源均可为空。
 */
data class WardrobePreview(
    /** 预览使用的手臂模型；NONE 表示无可用模型。 */
    val model: SkinModelType = SkinModelType.NONE,
    /** 磁盘 PNG 预览来源；不使用文件时为 null。 */
    val file: File? = null,
    /** 内置资源预览来源；不使用 assets 时为 null。 */
    val assetPath: String? = null,
    /** 已解析的 PNG 字节；未选中槽位时用于展示账号当前皮肤，无数据时为 null。 */
    val bytes: ByteArray? = null,
    /** 预览披风的纹理文件；为 null 时展示账号当前披风 */
    val capeFile: File? = null,
    /** 是否展示披风；空披风槽选中时为 false，模型不穿戴披风 */
    val showCape: Boolean = true
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as WardrobePreview

        if (showCape != other.showCape) return false
        if (model != other.model) return false
        if (file != other.file) return false
        if (assetPath != other.assetPath) return false
        if (!bytes.contentEquals(other.bytes)) return false
        if (capeFile != other.capeFile) return false

        return true
    }

    override fun hashCode(): Int {
        var result = showCape.hashCode()
        result = 31 * result + model.hashCode()
        result = 31 * result + file.hashCode()
        result = 31 * result + assetPath.hashCode()
        result = 31 * result + (bytes?.contentHashCode() ?: 0)
        result = 31 * result + capeFile.hashCode()
        return result
    }
}

/** 皮肤新增或编辑弹窗的状态。 */
data class WardrobeEditorState(
    /** 被编辑的衣橱槽 ID；null 表示新建或导入皮肤。 */
    val targetId: String?,
    /** 当前编辑的 PNG 缓存及模型。 */
    val skin: ChangeSkin.ChangeSkinData,
    /** 是否正在读取新图片。 */
    val importing: Boolean = false,
    /** 是否正在保存修改。 */
    val saving: Boolean = false
)

/** 删除确认弹窗的状态及受影响账号。 */
data class WardrobeDeleteState(
    val slot: WardrobeSlot,
    /** 仍绑定待删除皮肤、删除时需要重置的离线账号。 */
    val offlineAccounts: List<Account>,
    /** 是否正在执行删除。 */
    val deleting: Boolean = false
)

/** 账号衣橱页面的装配状态：跨域共享的账号、分区、预览与 Tab 可见性。 */
data class WardrobeShellUiState(
    /** 当前页面账号；null 表示账号不可用。 */
    val account: Account? = null,
    /** 当前展示分区；无披风可选时恒为 SKIN。 */
    val cabinet: WardrobeCabinet = WardrobeCabinet.SKIN,
    /** 合成预览：皮肤预览片叠加披风预览片。 */
    val preview: WardrobePreview = WardrobePreview(),
    /** 是否有披风可选，驱动顶部 Tab 可见性。 */
    val hasCapes: Boolean = false,
    /** 状态是否已就绪（供幂等打开判定）。 */
    val initialized: Boolean = false
)

/** 皮肤域衣橱界面状态。 */
data class WardrobeSkinUiState(
    /** 当前页面账号；null 表示账号不可用。 */
    val account: Account? = null,
    /** 用户导入的皮肤槽，不含清除皮肤槽。 */
    val library: List<WardrobeSlot> = emptyList(),
    val defaults: List<WardrobeSlot> = emptyList(),
    /** 各已缓存账号的在线皮肤槽，不限于当前账号。 */
    val online: List<WardrobeSlot> = emptyList(),
    /** 清除皮肤绑定的虚拟槽；无当前账号时为 null。 */
    val emptySlot: WardrobeSlot? = null,
    /** 当前选中槽；未选择或槽位已消失时为 null。 */
    val selectedSlot: WardrobeSlot? = null,
    /** 当前账号能否应用选中槽；无账号、未选择、正在使用或权限不足时为 false。 */
    val selectedSlotAllowed: Boolean = false,
    /** 选中槽的皮肤预览片；未选中时回退到账号当前皮肤。 */
    val preview: WardrobePreview = WardrobePreview(),
    val applying: Boolean = false,
    /** 是否显示应用高清皮肤前的警告弹窗。 */
    val hdWarning: Boolean = false,
    /** 编辑器状态；null 表示编辑器未打开。 */
    val editor: WardrobeEditorState? = null,
    /** 删除确认状态；null 表示未打开删除弹窗。 */
    val deletion: WardrobeDeleteState? = null
)

/** 披风域衣橱界面状态。 */
data class WardrobeCapeUiState(
    /** 当前页面账号；null 表示账号不可用。 */
    val account: Account? = null,
    /** 合并去重后的披风槽位，含清除披风槽。 */
    val capes: List<WardrobeCapeSlot> = emptyList(),
    /** 认证服务器披风槽位，单独分组展示，不含清除披风槽。 */
    val authCapes: List<WardrobeCapeSlot> = emptyList(),
    /** 是否有披风可选，驱动顶部 Tab 可见性与遇零回退。 */
    val hasCapes: Boolean = false,
    /** 当前选中的披风槽；未选择或槽位已消失时为 null。 */
    val selectedCapeSlot: WardrobeCapeSlot? = null,
    /** 当前账号能否应用选中的披风槽；无账号、未选择、正在使用或权限不足时为 false。 */
    val selectedCapeAllowed: Boolean = false,
    val applying: Boolean = false,
    /** 是否显示应用高清披风前的警告弹窗。 */
    val hdWarning: Boolean = false,
    /** 预览是否展示披风；空披风槽选中时为 false。 */
    val previewShowCape: Boolean = true,
    /** 预览披风的纹理文件；为 null 时展示账号当前披风。 */
    val previewCapeFile: File? = null
)