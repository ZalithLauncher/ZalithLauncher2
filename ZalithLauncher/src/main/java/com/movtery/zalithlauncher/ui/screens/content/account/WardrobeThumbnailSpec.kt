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

import android.content.Context
import com.movtery.petlib.ArmModel
import com.movtery.zalithlauncher.game.account.wardrobe.skin.DefaultSkins
import com.movtery.zalithlauncher.game.account.wardrobe.skin.toArmModel
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface WardrobeThumbnailSpec {
    /** 使用的剪辑名 */
    val clip: String

    /** 缓存键域标签 */
    val keyTag: String

    /** 状态键（触发重绘） */
    val stateKey: String

    /** 内容哈希（缓存键材料）*/
    val contentHash: String

    /** PetLib 臂型；自动检测为 null */
    val arm: ArmModel?
        get() = null

    /** 皮肤纹理字节 */
    suspend fun skinBytes(context: Context): ByteArray

    /** 披风纹理字节；不穿戴披风时为 null */
    suspend fun capeBytes(context: Context): ByteArray? = null

    data class Skin(val slot: WardrobeSlot) : WardrobeThumbnailSpec {
        override val clip = "wardrobe_idle"
        override val keyTag = "skin"
        override val stateKey = "${slot.id}|${slot.sha256}|${slot.model}"
        override val contentHash = slot.sha256
        override val arm get() = slot.model.toArmModel()

        override suspend fun skinBytes(context: Context): ByteArray = withContext(Dispatchers.IO) {
            when {
                slot.file != null -> slot.file.readBytes()
                slot.assetPath != null -> context.assets.open(slot.assetPath).use { it.readBytes() }
                else -> throw IOException("Skin source is missing: ${slot.id}")
            }
        }
    }

    data class Cape(val slot: WardrobeCapeSlot) : WardrobeThumbnailSpec {
        override val clip = "wardrobe_cape"
        override val keyTag = "cape"
        override val stateKey = "${slot.id}|${slot.hash}"
        override val contentHash = slot.hash
        override val arm get() = DefaultSkins.STEVE.defaultModel.toArmModel()

        override suspend fun skinBytes(context: Context): ByteArray = withContext(Dispatchers.IO) {
            context.assets.open(DefaultSkins.STEVE.defaultVariant.assetPath).use { it.readBytes() }
        }

        override suspend fun capeBytes(context: Context): ByteArray? = withContext(Dispatchers.IO) {
            slot.textureFile?.readBytes()
        }
    }
}
