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

package com.movtery.zalithlauncher.ui.screens.content.download

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import com.google.gson.JsonSyntaxException
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.coroutine.TaskFlowType
import com.movtery.zalithlauncher.coroutine.TaskSystem
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformClasses
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformVersion
import com.movtery.zalithlauncher.game.download.jvm_server.JvmCrashException
import com.movtery.zalithlauncher.game.download.jvm_server.isProcessStartRefused
import com.movtery.zalithlauncher.game.download.modpack.install.ModPackInfo
import com.movtery.zalithlauncher.game.download.modpack.install.ModPackInstaller
import com.movtery.zalithlauncher.game.version.download.DownloadFailedException
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.notification.NotificationManager
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.components.AppAlertDialog
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.NotificationCheck
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.screens.NestedNavDisplay
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.download.addon.download.DownloadAddonScreen
import com.movtery.zalithlauncher.ui.screens.content.download.addon.search.SearchModPackScreen
import com.movtery.zalithlauncher.ui.screens.content.elements.getVersionNameInvalidText
import com.movtery.zalithlauncher.ui.screens.navigateTo
import com.movtery.zalithlauncher.ui.screens.onBack
import com.movtery.zalithlauncher.ui.screens.rememberTransitionSpec
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.toastIfConflictingFlow
import com.movtery.zalithlauncher.viewmodel.ConfirmMobileDataOperation
import com.movtery.zalithlauncher.viewmodel.EventViewModel
import com.movtery.zalithlauncher.viewmodel.ModpackConfirmUseMobileDataOperation
import com.movtery.zalithlauncher.viewmodel.ModpackImportViewModel
import com.movtery.zalithlauncher.viewmodel.sendKeepScreen
import io.ktor.client.plugins.HttpRequestTimeoutException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException
import java.util.concurrent.TimeoutException
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.SerializationException

/** 整合包安装状态操作 */
private sealed interface ModPackInstallOperation {
    data object None : ModPackInstallOperation
    /** 警告整合包的兼容性，同意后将进行安装 */
    data class Warning(val version: PlatformVersion, val iconUrl: String?) : ModPackInstallOperation
    /** 开始安装 */
    data object Install : ModPackInstallOperation
    /** 警告通知权限，可以无视，并直接开始安装 */
    data class WarningForNotification(val version: PlatformVersion, val iconUrl: String?) : ModPackInstallOperation
    /** 整合包安装出现异常 */
    data class Error(val th: Throwable) : ModPackInstallOperation
    /** 整合包已成功安装 */
    data object Success : ModPackInstallOperation
}

private class ModPackViewModel: ViewModel() {
    var installOperation by mutableStateOf<ModPackInstallOperation>(ModPackInstallOperation.None)
    var confirmMobileDataOperation by mutableStateOf<ConfirmMobileDataOperation>(ConfirmMobileDataOperation.None)

    private var cleared = false

    /**
     * 等待用户在全局文本输入对话框中输入版本名称
     */
    suspend fun waitForVersionName(modPackInfo: ModPackInfo): String {
        return TaskSystem.awaitTextInput(
            title = androidText(R.string.download_install_input_version_name_title),
            initialValue = modPackInfo.name,
            validator = { name -> getVersionNameInvalidText(name) }
        )
    }

    //警告使用移动网络相关
    private var confirmMobileData : (Continuation<Boolean>)? = null
    suspend fun waitForConfirmMobileData(): Boolean {
        if (cleared) throw CancellationException()
        return suspendCancellableCoroutine { cont ->
            confirmMobileData = cont
            confirmMobileDataOperation = ConfirmMobileDataOperation.Waiting
            cont.invokeOnCancellation {
                confirmMobileData = null
                confirmMobileDataOperation = ConfirmMobileDataOperation.None
            }
        }
    }

    /**
     * 用户是否确认使用移动网络
     */
    fun confirmUseMobileData(use: Boolean) {
        //恢复continuation
        confirmMobileData?.resume(use)
        confirmMobileData = null
        confirmMobileDataOperation = ConfirmMobileDataOperation.None
    }

    fun install(
        context: Context,
        version: PlatformVersion,
        iconUrl: String?,
        onStart: () -> Unit = {},
        onStop: () -> Unit = {},
    ) {
        if (TaskSystem.toastIfConflictingFlow(context, TaskFlowType.GAME_INSTALL)) return
        installOperation = ModPackInstallOperation.Install
        ModPackInstaller(
            context = context,
            version = version,
            iconUrl = iconUrl,
            scope = TaskSystem.applicationScope,
            waitForVersionName = ::waitForVersionName,
            waitForConfirmMobileData = ::waitForConfirmMobileData
        ).also {
            it.installModPack(
                onInstalled = { version ->
                    VersionsManager.refresh("[Modpack] ModPackInstaller.onInstalled", version)
                    installOperation = ModPackInstallOperation.Success
                    onStop()
                },
                onCancelled = {
                    installOperation = ModPackInstallOperation.None
                    confirmMobileDataOperation = ConfirmMobileDataOperation.None
                    onStop()
                },
                onError = { th ->
                    installOperation = ModPackInstallOperation.Error(th)
                    onStop()
                }
            )
        }
        onStart()
    }

    override fun onCleared() {
        cleared = true
        confirmMobileData?.resumeWith(Result.failure(CancellationException()))
        confirmMobileData = null
    }
}

@Composable
private fun rememberModPackViewModel(
    key: NestedNavKey.DownloadModPack
): ModPackViewModel {
    return viewModel(
        key = key.toString()
    ) {
        ModPackViewModel()
    }
}

@Composable
fun DownloadModPackScreen(
    key: NestedNavKey.DownloadModPack,
    mainScreenKey: TitledNavKey?,
    downloadScreenKey: TitledNavKey?,
    downloadModPackScreenKey: TitledNavKey?,
    onCurrentKeyChange: (TitledNavKey?) -> Unit,
    importerViewModel: ModpackImportViewModel,
    eventViewModel: EventViewModel
) {
    val viewModel: ModPackViewModel = rememberModPackViewModel(key)

    val context = LocalContext.current
    val backStack = key.backStack
    val stackTopKey = backStack.lastOrNull()
    LaunchedEffect(stackTopKey) {
        onCurrentKeyChange(stackTopKey)
    }

    ModPackInstallOperation(
        operation = viewModel.installOperation,
        updateOperation = { viewModel.installOperation = it },
        onInstall = { version, iconUrl ->
            viewModel.install(
                context = context,
                version = version,
                iconUrl = iconUrl,
                onStart = {
                    eventViewModel.sendKeepScreen(true)
                },
                onStop = {
                    eventViewModel.sendKeepScreen(false)
                }
            )
        }
    )

    //用户确认使用移动网络 操作流程
    ModpackConfirmUseMobileDataOperation(
        operation = viewModel.confirmMobileDataOperation,
        onConfirmUse = { use ->
            viewModel.confirmUseMobileData(use)
        }
    )

    if (backStack.isNotEmpty()) {
        NestedNavDisplay(
            ownerKey = key,
            backStack = backStack,
            modifier = Modifier.fillMaxSize(),
            onBack = {
                onBack(backStack)
            },
            extraDecorators = listOf(
                rememberViewModelStoreNavEntryDecorator()
            ),
            transitionSpec = rememberTransitionSpec(),
            popTransitionSpec = rememberTransitionSpec(),
            entryProvider = entryProvider {
                entry<NormalNavKey.SearchModPack> {
                    SearchModPackScreen(
                        mainScreenKey = mainScreenKey,
                        downloadScreenKey = downloadScreenKey,
                        downloadModPackScreenKey = key,
                        downloadModPackScreenCurrentKey = downloadModPackScreenKey,
                        viewModel = importerViewModel,
                        eventViewModel = eventViewModel
                    ) { platform, projectId, iconUrl ->
                        backStack.navigateTo(
                            NormalNavKey.DownloadAddon(platform, projectId, PlatformClasses.MOD_PACK, iconUrl)
                        )
                    }
                }
                entry<NormalNavKey.DownloadAddon> { addonKey ->
                    DownloadAddonScreen(
                        mainScreenKey = mainScreenKey,
                        parentScreenKey = key,
                        parentCurrentKey = downloadScreenKey,
                        currentKey = downloadModPackScreenKey,
                        key = addonKey,
                        eventViewModel = eventViewModel,
                        onItemClicked = { _, version, iconUrl, _ ->
                            if (TaskSystem.toastIfConflictingFlow(context, TaskFlowType.GAME_INSTALL)) return@DownloadAddonScreen
                            if (viewModel.installOperation !is ModPackInstallOperation.None) {
                                //不是待安装状态，拒绝此次安装
                                return@DownloadAddonScreen
                            }
                            viewModel.installOperation = if (!NotificationManager.checkNotificationEnabled(context)) {
                                //警告通知权限
                                ModPackInstallOperation.WarningForNotification(version, iconUrl)
                            } else {
                                ModPackInstallOperation.Warning(version, iconUrl)
                            }
                        }
                    )
                }
            }
        )
    } else {
        Box(Modifier.fillMaxSize())
    }
}

@Composable
private fun ModPackInstallOperation(
    operation: ModPackInstallOperation,
    updateOperation: (ModPackInstallOperation) -> Unit,
    onInstall: (PlatformVersion, iconUrl: String?) -> Unit
) {
    when (operation) {
        is ModPackInstallOperation.None -> {}
        is ModPackInstallOperation.WarningForNotification -> {
            NotificationCheck(
                text = stringResource(R.string.notification_data_jvm_service_message),
                onGranted = {
                    //权限被授予，开始安装
                    updateOperation(ModPackInstallOperation.Warning(operation.version, operation.iconUrl))
                },
                onIgnore = {
                    //用户不想授权，但是支持继续进行安装
                    updateOperation(ModPackInstallOperation.Warning(operation.version, operation.iconUrl))
                },
                onDismiss = {
                    updateOperation(ModPackInstallOperation.None)
                }
            )
        }
        is ModPackInstallOperation.Warning -> {
            //警告整合包的兼容性（免责声明）
            SimpleAlertDialog(
                title = stringResource(R.string.generic_warning),
                text = {
                    Text(text = stringResource(R.string.download_modpack_warning1))
                    Text(text = stringResource(R.string.download_modpack_warning2))

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.download_modpack_warning3),
                        fontWeight = FontWeight.Bold
                    )
                },
                confirmText = stringResource(R.string.download_install),
                onCancel = {
                    updateOperation(ModPackInstallOperation.None)
                },
                onConfirm = {
                    onInstall(operation.version, operation.iconUrl)
                }
            )
        }
        is ModPackInstallOperation.Install -> {}
        is ModPackInstallOperation.Error -> {
            val th = operation.th
            Logger.error("InstallModpack", "Failed to download the game!", th)
            val message = when (th) {
                is HttpRequestTimeoutException, is SocketTimeoutException, is TimeoutException -> stringResource(R.string.error_timeout)
                is UnknownHostException, is UnresolvedAddressException -> stringResource(R.string.error_network_unreachable)
                is ConnectException -> stringResource(R.string.error_connection_failed)
                is SerializationException, is JsonSyntaxException -> stringResource(R.string.error_parse_failed)
                is JvmCrashException -> stringResource(R.string.download_install_error_jvm_crash, th.code)
                is DownloadFailedException -> stringResource(R.string.download_install_error_download_failed)
                else -> when {
                    th.isProcessStartRefused() -> stringResource(R.string.download_install_error_process_start)
                    else -> th.localizedMessage ?: th.message ?: th::class.qualifiedName ?: "Unknown error"
                }
            }
            val dismiss = {
                updateOperation(ModPackInstallOperation.None)
            }
            AppAlertDialog(
                onDismissRequest = dismiss,
                title = {
                    Text(text = stringResource(R.string.download_install_error_title))
                },
                text = {
                    val scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fadeEdge(state = scrollState)
                            .verticalScrollWithBar(state = scrollState),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = stringResource(R.string.download_install_error_message))
                        Text(text = message)
                    }
                },
                confirmButton = {
                    Button(onClick = dismiss) {
                        MarqueeText(text = stringResource(R.string.generic_confirm))
                    }
                }
            )
        }
        is ModPackInstallOperation.Success -> {
            SimpleAlertDialog(
                title = stringResource(R.string.download_install_success_title),
                text = stringResource(R.string.download_install_success_message)
            ) {
                updateOperation(ModPackInstallOperation.None)
            }
        }
    }
}