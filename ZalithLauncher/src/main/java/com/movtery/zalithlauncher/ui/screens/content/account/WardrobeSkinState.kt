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

import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinModelType
import java.io.File

sealed interface ChangeSkin {
    data class ChangeSkinData(
        val cacheFile: File,
        val data: SkinModel
    ) : ChangeSkin

    sealed interface SkinModel {
        data object Rejected : SkinModel
        data class Model(val model: SkinModelType) : SkinModel

        fun getModelType(): SkinModelType = when (this) {
            Rejected -> SkinModelType.STEVE
            is Model -> model
        }

        fun getModelTypeNullable(): SkinModelType? = when (this) {
            Rejected -> null
            is Model -> model
        }
    }
}
