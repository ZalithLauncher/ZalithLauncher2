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

package com.movtery.zalithlauncher.ui.vulkan_checker

import com.movtery.zalithlauncher.utils.device.VulkanCapabilities
import com.movtery.zalithlauncher.utils.device.VulkanCheckRequest

/**
 * Vulkan 检查器 UI 操作状态
 */
sealed interface VCOperation {
    data object None: VCOperation

    /**
     * Vulkan 检查提示对话框
     */
    data class Tip(val request: VulkanCheckRequest): VCOperation

    /**
     * @param data 检查结果
     * @param driverName 所选驱动名，使用系统驱动检测时为 null
     * @param usedCustomDriver 检测结果是否来自所选驱动
     */
    data class Result(
        val data: VulkanCapabilities?,
        val driverName: String? = null,
        val usedCustomDriver: Boolean = false
    ): VCOperation
}