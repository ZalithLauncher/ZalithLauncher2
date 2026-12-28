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

package com.movtery.zalithlauncher.game.account.wardrobe.shared

/** 应用及本地镜像同步的状态。 */
enum class WardrobeApplyStatus {
    /** 已应用，相关本地状态已更新。 */
    APPLIED,
    /** 远端已应用，但本地在线快照尚未同步确认。 */
    REMOTE_APPLIED_LOCAL_SYNC_PENDING
}

/** 应用结果，远端成功与本地同步失败可同时存在。 */
data class WardrobeApplyResult(
    val status: WardrobeApplyStatus,
    /** 非致命或本地同步阶段的错误；无附加错误时为 null。 */
    val error: Throwable? = null
)
