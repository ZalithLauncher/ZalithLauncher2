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
package com.movtery.zalithlauncher.coroutine

/**
 * 任务流类型，用于任务流注册表中的身份标识，以及任务流之间的互斥判断
 * @param exclusiveWithSelf 该类型的任务流是否与同类型的其他任务流互斥
 */
enum class TaskFlowType(
    val exclusiveWithSelf: Boolean = false
) {
    /** 安装游戏 */
    GAME_INSTALL(exclusiveWithSelf = true),
    /** 启动游戏 */
    GAME_LAUNCH(exclusiveWithSelf = true),
    /** 导出整合包 */
    PACK_EXPORT(exclusiveWithSelf = true),
    /** 清理游戏资源文件 */
    ASSET_CLEANUP(exclusiveWithSelf = true),
    /** 更新模组 */
    MOD_UPDATE(exclusiveWithSelf = true);

    /**
     * 判断本任务类型是否与 [other] 任务类型互斥：
     * 1. 双方都在互斥池中：与池内其他任何任务类型互斥
     * 2. 同类型且 [exclusiveWithSelf] 为 true：与自己互斥
     */
    fun conflictsWith(other: TaskFlowType): Boolean {
        if (this in MUTUAL_EXCLUSION_POOL && other in MUTUAL_EXCLUSION_POOL) return true
        if (this == other) return exclusiveWithSelf
        return false
    }

    companion object {
        /**
         * 互斥池
         *
         * 池内的任务类型与池内其他任何任务类型互斥
         */
        val MUTUAL_EXCLUSION_POOL: Set<TaskFlowType> = setOf(
            GAME_INSTALL,
            GAME_LAUNCH,
            PACK_EXPORT,
            ASSET_CLEANUP,
            MOD_UPDATE
        )
    }
}