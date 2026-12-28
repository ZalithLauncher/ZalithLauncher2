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

import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "SkinFileDownloader"

data class YggdrasilSkin(
    val url: String,
    val modelType: SkinModelType
)

data class YggdrasilProfile(
    val skin: YggdrasilSkin?,
    val capeUrl: String?
)

class SkinFileDownloader: WardrobeDownloader() {
    /** 读取外置认证账号当前使用的皮肤与披风；远端两者皆无时返回 null */
    suspend fun fetchOrNull(url: String, uuid: String): YggdrasilProfile? {
        val valueObject = yggdrasil(url, uuid)
        val textures = valueObject
            .get("textures")
            ?.takeIf { it.isJsonObject }?.asJsonObject
        val skinObject = textures
            ?.get("SKIN")
            ?.takeIf { it.isJsonObject }?.asJsonObject
        val capeUrl = textures
            ?.get("CAPE")
            ?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("url")?.asString
        if (skinObject == null && capeUrl == null) return null

        val skin = skinObject?.let {
            val skinUrl = it.get("url").asString
            val skinModelType = runCatching {
                it.takeIf { skin ->
                    skin.has("metadata")
                }?.get("metadata")?.let {
                    //仅在玩家模型为细臂时，才会存在metadata字段，否则为粗臂
                    //Wiki：https://zh.minecraft.wiki/w/Mojang_API#%E8%8E%B7%E5%8F%96%E7%8E%A9%E5%AE%B6%E7%9A%84%E7%9A%AE%E8%82%A4%E5%92%8C%E6%8A%AB%E9%A3%8E
                    SkinModelType.ALEX
                } ?: SkinModelType.STEVE
            }.getOrElse {
                Logger.warning(TAG, "Can not get skin model type.")
                SkinModelType.NONE
            }
            YggdrasilSkin(skinUrl, skinModelType)
        }
        return YggdrasilProfile(skin = skin, capeUrl = capeUrl)
    }
}