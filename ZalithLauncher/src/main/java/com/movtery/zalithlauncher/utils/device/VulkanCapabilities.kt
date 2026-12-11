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

package com.movtery.zalithlauncher.utils.device

import androidx.annotation.Keep
import com.movtery.zalithlauncher.game.plugin.driver.Driver
import com.movtery.zalithlauncher.utils.logging.Logger
import org.apache.commons.io.FileUtils
import java.io.File

private const val TAG = "VulkanCapabilities"

/**
 * 设备的原始 Vulkan 支持情况
 */
@Keep
data class VulkanCapabilities(
    val apiVersionMajor: Int,
    val apiVersionMinor: Int,
    val apiVersionPatch: Int,
    val extensions: List<String>,
    val features: Map<String, Boolean>,
    val usedCustomDriver: Boolean = false
) {
    /** Vulkan 版本字符串 */
    val versionString: String
        get() = "$apiVersionMajor.$apiVersionMinor.$apiVersionPatch"

    /** 检查 Vulkan 版本是否至少为 1.2 */
    val isVersionSupported: Boolean
        get() = apiVersionMajor > 1 || (apiVersionMajor == 1 && apiVersionMinor >= 2)
}

@Keep
fun interface VulkanLogCallback {
    fun log(level: String, message: String)
}

@Keep
object VulkanChecker {
    init {
        try {
            System.loadLibrary("vulkan_check")
            nativeSetLogCallback { level, msg ->
                when (level) {
                    "INFO" -> Logger.info(TAG, msg)
                    "WARN" -> Logger.warning(TAG, msg)
                    "ERROR" -> Logger.error(TAG, msg)
                    else -> Logger.debug(TAG, msg)
                }
            }
        } catch (e: UnsatisfiedLinkError) {
            Logger.error(TAG, "Failed to load vulkan_check library", e)
        }
    }

    /**
     * 查询设备 Vulkan 支持情况
     * @param useCustomDriver 是否经 [driver] 声明的自定义驱动检测
     * @return 如果不支持 Vulkan 或初始化失败，返回 null
     */
    fun checkCapabilities(
        useCustomDriver: Boolean,
        driver: Driver?,
        cacheDir: File?
    ): VulkanCapabilities? {
        return try {
            // 原生侧把该目录作为驱动补丁文件的输出目录，不存在时 dlopen 补丁会直接失败
            cacheDir?.mkdirs()
            nativeCheckVulkan(
                useCustomDriver = useCustomDriver,
                nativeDir = driver?.path,
                driverLib = driver?.lib,
                driverGpu = driver?.gpu?.id,
                cacheDir = cacheDir?.absolutePath,
            )?.also { caps ->
                Logger.info(TAG, "Vulkan version: ${caps.versionString}")
                Logger.info(TAG, "Version >= 1.2: ${caps.isVersionSupported}")
                caps.profileSupport().forEach { profile ->
                    Logger.info(
                        TAG,
                        "Minecraft ${profile.versionRangeText} Vulkan supported: ${profile.supported}"
                    )
                    if (!profile.supported) {
                        val support = caps.supportFor(profile.since)
                        val missing = (support.missingRequired + support.missingOptional)
                            .joinToString { it.dependency.name }
                        Logger.warning(
                            TAG,
                            "Minecraft ${profile.versionRangeText} missing: $missing"
                        )
                    }
                }
            }
        } catch (e: UnsatisfiedLinkError) {
            Logger.error(TAG, "Native library or method not found", e)
            null
        } catch (e: Exception) {
            Logger.error(TAG, "Native check failed", e)
            null
        } finally {
            FileUtils.deleteQuietly(cacheDir)
        }
    }

    @Keep
    @JvmStatic
    private external fun nativeSetLogCallback(callback: VulkanLogCallback)

    @Keep
    @JvmStatic
    private external fun nativeCheckVulkan(
        useCustomDriver: Boolean,
        nativeDir: String?,
        driverLib: String?,
        driverGpu: String?,
        cacheDir: String?
    ): VulkanCapabilities?
}
