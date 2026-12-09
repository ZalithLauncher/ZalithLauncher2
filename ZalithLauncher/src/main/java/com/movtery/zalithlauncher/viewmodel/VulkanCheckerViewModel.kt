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

package com.movtery.zalithlauncher.viewmodel

import androidx.annotation.Keep
import androidx.lifecycle.ViewModel
import com.movtery.zalithlauncher.game.plugin.driver.Driver
import com.movtery.zalithlauncher.game.plugin.driver.DriverPluginManager
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.utils.isLowerVer
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.setting.launcherMMKV
import com.movtery.zalithlauncher.ui.vulkan_checker.VCOperation
import com.movtery.zalithlauncher.utils.GSON
import com.movtery.zalithlauncher.utils.device.VulkanCapabilities
import com.movtery.zalithlauncher.utils.device.VulkanChecker
import com.movtery.zalithlauncher.utils.device.VulkanRequirements
import com.movtery.zalithlauncher.utils.device.normalizeMcVersion
import com.movtery.zalithlauncher.utils.device.profileSupport
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume

private const val TAG = "VulkanCheckerViewModel"
private const val KEY_VULKAN_CHECK_RECORD = "vulkanCheckRecord"

@Keep
data class VulkanCheckRecord(
//    val useTurnip: Boolean,
    /** 默认 false 兼容旧数据：useTurnip 改名前的记录按系统驱动状态解码 */
    val useCustomDriver: Boolean = false,
    val driverPath: String = "",
    /** 检测所用驱动库文件名，用于区分同目录下换库的插件 */
    val driverLib: String = "",
    /** 检测所用驱动适配的 GPU 家族 */
    val driverGpu: String = "",
    /** 设备可支持的 Minecraft 版本范围，[Range.until] 为排他上界，null 表示无上界 */
    val supportedRanges: List<Range> = emptyList(),
    val version: Int = 0,
) {
    @Keep
    data class Range(
        val since: String,
        val until: String?
    )

    /** 判断指定 Minecraft 版本是否落在已支持的版本范围内 */
    fun isSupported(mcVersion: String): Boolean {
        return supportedRanges.any { range ->
            !mcVersion.isLowerVer(range.since) &&
                    (range.until == null || mcVersion.isLowerVer(range.until))
        }
    }
}

class VulkanCheckerViewModel: ViewModel() {
    private val _vcOperation = MutableStateFlow<VCOperation>(VCOperation.None)
    val vcOperation = _vcOperation.asStateFlow()

    private val mutex = Mutex()

    var vulkanCheckerCont: (Continuation<Unit>)? = null
        private set

    fun changeOperation(operation: VCOperation) {
        _vcOperation.update { operation }
    }

    suspend fun waitForVulkanChecker(version: Version) {
        suspendCancellableCoroutine { cont ->
            vulkanCheckerCont = cont
            changeOperation(VCOperation.Tip(version))

            cont.invokeOnCancellation {
                vulkanCheckerCont = null
            }
        }
    }

    fun resumeCont() {
        vulkanCheckerCont?.resume(Unit)
        vulkanCheckerCont = null
    }

    suspend fun check(version: Version): VCOperation.Result {
        return mutex.withLock {
            val driver = DriverPluginManager.getDriver(version.getDriver())
            val useCustomDriver = useCustomDriver(version)
            val capabilities = doCheck(useCustomDriver, driver)
            saveRecord(
                VulkanCheckRecord(
                    useCustomDriver = useCustomDriver,
                    driverPath = driverPath(useCustomDriver, driver),
                    driverLib = driverLib(useCustomDriver, driver),
                    driverGpu = driverGpu(useCustomDriver, driver),
                    supportedRanges = capabilities?.profileSupport()
                        ?.filter { it.supported }
                        ?.map { VulkanCheckRecord.Range(since = it.since, until = it.until) }
                        ?: emptyList(),
                    version = VulkanRequirements.VULKAN_REQUIREMENTS_VERSION
                )
            )
            VCOperation.Result(
                data = capabilities,
                driverName = driver.name.takeIf { useCustomDriver },
                usedCustomDriver = capabilities?.usedCustomDriver == true,
            )
        }
    }

    suspend fun ensureSupported(version: Version): Boolean {
        val driver = DriverPluginManager.getDriver(version.getDriver())
        val useCustomDriver = useCustomDriver(version)
        val mcVersion = version.getVersionInfo()?.minecraftVersion?.let(::normalizeMcVersion)

        loadRecord()?.takeIf { last ->
            //判断是否使用当前版本的检查器进行检测，版本不一致则数据失效重新检查
            last.version == VulkanRequirements.VULKAN_REQUIREMENTS_VERSION &&
            // 判断自定义驱动环境是否不一致，不一致则数据失效重新检查
            last.useCustomDriver == useCustomDriver &&
            last.driverPath == driverPath(useCustomDriver, driver) &&
            last.driverLib == driverLib(useCustomDriver, driver) &&
            last.driverGpu == driverGpu(useCustomDriver, driver)
        }?.let {
            //同一驱动状态下设备能力不变，直接按已支持的版本范围判定
            return mcVersion != null && it.isSupported(mcVersion)
        }

        //记录不存在或驱动状态不一致时走完整的检测流程，检测完成后结果已保存
        waitForVulkanChecker(version)
        val record = loadRecord() ?: return false
        return mcVersion != null && record.isSupported(mcVersion)
    }

    private fun driverPath(useCustomDriver: Boolean, driver: Driver): String {
        return if (useCustomDriver) driver.path else ""
    }

    private fun driverLib(useCustomDriver: Boolean, driver: Driver): String {
        return if (useCustomDriver) driver.lib else ""
    }

    private fun driverGpu(useCustomDriver: Boolean, driver: Driver): String {
        return if (useCustomDriver) driver.gpu.id else ""
    }

    private fun useCustomDriver(version: Version): Boolean {
        // 未要求使用系统驱动时，按实际会加载的驱动（含内置 Turnip）检测
        return !version.isZinkPreferSystemDriverEnabled()
    }

    private suspend fun doCheck(useCustomDriver: Boolean, driver: Driver): VulkanCapabilities? {
        return withContext(Dispatchers.IO) {
            VulkanChecker.checkCapabilities(
                useCustomDriver = useCustomDriver,
                driver = driver.takeIf { useCustomDriver },
                cacheDir = File(PathManager.DIR_CACHE, "vulkan_temp").takeIf { useCustomDriver }
            )
        }
    }

    private fun loadRecord(): VulkanCheckRecord? {
        val json = launcherMMKV().getString(KEY_VULKAN_CHECK_RECORD, null) ?: return null
        return runCatching {
            GSON.fromJson(json, VulkanCheckRecord::class.java)
        }.onFailure { e ->
            Logger.warning(TAG, "Failed to read vulkan check record", e)
        }.getOrNull()
    }

    private fun saveRecord(record: VulkanCheckRecord) {
        runCatching {
            launcherMMKV()
                .putString(KEY_VULKAN_CHECK_RECORD, GSON.toJson(record))
                .apply()
        }.onFailure { e ->
            Logger.warning(TAG, "Failed to save vulkan check record", e)
        }
    }
}