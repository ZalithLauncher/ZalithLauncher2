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

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.context.copyLocalFile
import com.movtery.zalithlauncher.coroutine.TaskSystem
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.accountErrorText
import com.movtery.zalithlauncher.game.account.addOtherServer
import com.movtery.zalithlauncher.game.account.auth_server.AuthServerHelper
import com.movtery.zalithlauncher.game.account.auth_server.data.AuthServer
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.isReloginRequired
import com.movtery.zalithlauncher.game.account.localLogin
import com.movtery.zalithlauncher.game.account.microsoftLogin
import com.movtery.zalithlauncher.game.account.wardrobe.AccountSkinStore
import com.movtery.zalithlauncher.game.account.wardrobe.AccountSkinUsage
import com.movtery.zalithlauncher.game.account.wardrobe.DefaultSkin
import com.movtery.zalithlauncher.game.account.wardrobe.DefaultSkins
import com.movtery.zalithlauncher.game.account.wardrobe.InvalidSkinException
import com.movtery.zalithlauncher.game.account.wardrobe.OwnedOnlineSkin
import com.movtery.zalithlauncher.game.account.wardrobe.ResolvedAccountSkin
import com.movtery.zalithlauncher.game.account.wardrobe.SkinModelType
import com.movtery.zalithlauncher.game.account.wardrobe.SkinType
import com.movtery.zalithlauncher.game.account.wardrobe.WardrobeApplyResult
import com.movtery.zalithlauncher.game.account.wardrobe.WardrobeApplyStatus
import com.movtery.zalithlauncher.game.account.wardrobe.WardrobeEntry
import com.movtery.zalithlauncher.game.account.wardrobe.WardrobeHashCollisionException
import com.movtery.zalithlauncher.game.account.wardrobe.WardrobeImportResult
import com.movtery.zalithlauncher.game.account.wardrobe.WardrobeImportType
import com.movtery.zalithlauncher.game.account.wardrobe.toSkinModelType
import com.movtery.zalithlauncher.game.account.wardrobe.validateSkinPng
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.screens.content.account.ChangeSkin
import com.movtery.zalithlauncher.ui.screens.content.account.WARDROBE_EMPTY_SLOT_ID
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeDeleteState
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeEditorState
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeGroup
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobePreview
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeSlot
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeUiState
import com.movtery.zalithlauncher.ui.screens.content.account.canApplyWardrobeSlot
import com.movtery.zalithlauncher.ui.screens.content.elements.AccountOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.LocalLoginOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.LoginMenuOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.MicrosoftLoginOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.OtherLoginOperation
import com.movtery.zalithlauncher.ui.screens.content.elements.ServerOperation
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.network.toLocal
import com.movtery.zalithlauncher.utils.string.getMessageOrToString
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.plugins.ResponseException as KtorResponseException
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine as kotlinxCombine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "AccountManageViewModel"

/**
 * 账号管理界面用户意图 (MVI Intent)
 * 封装了 UI 层发出的所有操作请求
 */
sealed interface AccountManageIntent {
    /** 呼出账号登录菜单 */
    data class UpdateLoginMenuOp(val operation: LoginMenuOperation) : AccountManageIntent

    data class UpdateMicrosoftLoginOp(val operation: MicrosoftLoginOperation) :
        AccountManageIntent

    data class UpdateLocalLoginOp(val operation: LocalLoginOperation) : AccountManageIntent
    data class UpdateOtherLoginOp(val operation: OtherLoginOperation) : AccountManageIntent
    data class UpdateServerOp(val operation: ServerOperation) : AccountManageIntent
    data class UpdateAccountOp(val operation: AccountOperation) : AccountManageIntent

    /** 执行微软登录流程 */
    data class PerformMicrosoftLogin(
        val useSystemBrowser: Boolean,
        val toWeb: (url: String) -> Unit,
        val toSystemBrowser: (url: String) -> Unit,
        val backToMain: () -> Unit,
        val checkIfInWebScreen: () -> Boolean
    ) : AccountManageIntent

    /** 创建新的离线账号 */
    data class CreateLocalAccount(val userName: String, val userUUID: String?) :
        AccountManageIntent

    /** 使用第三方验证服务器进行登录 */
    data class LoginWithOtherServer(
        val server: AuthServer,
        val email: String,
        val pass: String
    ) : AccountManageIntent

    /** 添加新的 Yggdrasil 验证服务器 */
    data class AddServer(val url: String) : AccountManageIntent

    /** 删除指定的验证服务器 */
    data class DeleteServer(val server: AuthServer) : AccountManageIntent

    /** 删除账号及其相关数据 */
    data class DeleteAccount(val account: Account) : AccountManageIntent

    /** 刷新账号的登录凭据（Token） */
    data class RefreshAccount(val account: Account) : AccountManageIntent

    /** 凭据失效后，使用新密码重新登录外置账号 */
    data class ReloginOtherAccount(
        val account: Account,
        val password: String
    ) : AccountManageIntent

    /** 打开指定账号的衣橱 */
    data class OpenWardrobe(val account: Account) : AccountManageIntent
}

/**
 * 账号管理界面 ViewModel
 * 
 * 核心逻辑处理器，负责将 Intent 转化为状态更新或副作用。
 * 通过 ApplicationContext 避免了 Activity 生命周期导致的内存泄漏。
 * 
 * @property context 全局应用上下文
 */
@HiltViewModel(assistedFactory = AccountManageViewModel.Factory::class)
class AccountManageViewModel @AssistedInject constructor(
    @Assisted private val eventViewModel: EventViewModel,
    @Assisted private val submitError: (ErrorViewModel.ThrowableMessage) -> Unit,
    @param:ApplicationContext private val context: Context
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(
            eventViewModel: EventViewModel,
            submitError: (ErrorViewModel.ThrowableMessage) -> Unit
        ): AccountManageViewModel
    }
    private val _loginMenuOp = MutableStateFlow<LoginMenuOperation>(LoginMenuOperation.None)

    private val _microsoftLoginOp =
        MutableStateFlow<MicrosoftLoginOperation>(MicrosoftLoginOperation.None)
    private val _localLoginOp = MutableStateFlow<LocalLoginOperation>(LocalLoginOperation.None)
    private val _otherLoginOp = MutableStateFlow<OtherLoginOperation>(OtherLoginOperation.None)
    private val _serverOp = MutableStateFlow<ServerOperation>(ServerOperation.None)
    private val _accountOp = MutableStateFlow<AccountOperation>(AccountOperation.None)

    /**
     * 登录相关操作状态流统一管理
     */
    val loginUiState: StateFlow<LoginUiState> = kotlinxCombine(
        _loginMenuOp,
        _microsoftLoginOp,
        _localLoginOp,
        _otherLoginOp
    ) { loginMenuOp, microsoftLoginOp, localLoginOp, otherLoginOp ->
        LoginUiState(
            menuOp = loginMenuOp,
            microsoftOp = microsoftLoginOp,
            localOp = localLoginOp,
            otherOp = otherLoginOp
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LoginUiState()
    )

    data class LoginUiState(
        val menuOp: LoginMenuOperation = LoginMenuOperation.None,
        val microsoftOp: MicrosoftLoginOperation = MicrosoftLoginOperation.None,
        val localOp: LocalLoginOperation = LocalLoginOperation.None,
        val otherOp: OtherLoginOperation = OtherLoginOperation.None
    )

    /**
     * 账号数据状态流统一管理
     */
    val profileUiState: StateFlow<ProfileUiState> = kotlinxCombine(
        AccountsManager.accountsFlow,
        AccountsManager.currentAccountFlow,
        AccountsManager.authServersFlow
    ) { accounts, currentAccount, authServers ->
        ProfileUiState(
            accounts = accounts,
            currentAccount = currentAccount,
            authServers = authServers
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ProfileUiState()
    )

    data class ProfileUiState(
        val accounts: List<Account> = emptyList(),
        val currentAccount: Account? = null,
        val authServers: List<AuthServer> = emptyList()
    )

    /**
     * 数据相关操作状态流统一管理
     */
    val operationUiState: StateFlow<OperationUiState> = kotlinxCombine(
        _serverOp,
        _accountOp
    ) { serverOp, accountOp ->
        OperationUiState(serverOp, accountOp)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = OperationUiState()
    )

    data class OperationUiState(
        val serverOp: ServerOperation = ServerOperation.None,
        val accountOp: AccountOperation = AccountOperation.None
    )

    // region 衣橱

    /** 衣橱目标账号；导航键仅用于页面展示与进程恢复，状态以此为准 */
    private val _wardrobeTarget = MutableStateFlow<Account?>(null)
    val wardrobeTarget: StateFlow<Account?> = _wardrobeTarget.asStateFlow()

    private val _wardrobeUiState = MutableStateFlow(WardrobeUiState())

    /** 衣橱页面状态流；打开衣橱时同步写入目标账号，页面切换前即就绪 */
    val wardrobeUiState: StateFlow<WardrobeUiState> = _wardrobeUiState.asStateFlow()

    private var selectedSlotId: String? = null
    private var applyJob: Job? = null
    private var editorJob: Job? = null
    private var deleteJob: Job? = null
    // 最近一次在 IO 线程解析的账号当前皮肤，供主线程回退预览复用
    private var currentSkinSnapshot: ResolvedAccountSkin? = null

    init {
        viewModelScope.launch {
            kotlinxCombine(
                AccountsManager.accountsFlow,
                AccountSkinStore.revision,
                _wardrobeTarget
            ) { accounts, _, target ->
                accounts to target
            }.collect { (accounts, target) ->
                try {
                    rebuildWardrobeState(accounts, target)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 重建失败时保留上一次状态，等待下一个修订号重试
                    Logger.error(TAG, "Failed to rebuild the wardrobe state", e)
                }
            }
        }
    }

    // endregion

    /**
     * 处理来自 UI 层的所有 Intent
     */
    fun onIntent(intent: AccountManageIntent) {
        when (intent) {
            is AccountManageIntent.UpdateLoginMenuOp ->
                _loginMenuOp.value = intent.operation

            is AccountManageIntent.UpdateMicrosoftLoginOp ->
                _microsoftLoginOp.value = intent.operation

            is AccountManageIntent.UpdateLocalLoginOp -> _localLoginOp.value = intent.operation
            is AccountManageIntent.UpdateOtherLoginOp -> _otherLoginOp.value = intent.operation
            is AccountManageIntent.UpdateServerOp -> _serverOp.value = intent.operation
            is AccountManageIntent.UpdateAccountOp -> _accountOp.value = intent.operation

            is AccountManageIntent.PerformMicrosoftLogin -> performMicrosoftLogin(intent)
            is AccountManageIntent.CreateLocalAccount -> createLocalAccount(
                intent.userName,
                intent.userUUID
            )

            is AccountManageIntent.LoginWithOtherServer -> loginWithOtherServer(intent)
            is AccountManageIntent.AddServer -> addServer(intent.url)
            is AccountManageIntent.DeleteServer -> deleteServer(intent.server)
            is AccountManageIntent.DeleteAccount -> deleteAccount(intent.account)
            is AccountManageIntent.RefreshAccount -> refreshAccount(intent.account)
            is AccountManageIntent.ReloginOtherAccount -> reloginOtherAccount(intent)
            is AccountManageIntent.OpenWardrobe -> openWardrobe(intent.account)
        }
    }

    /** 内部方法：发送错误通知 */
    private fun emitError(title: AndroidStringText, message: AndroidStringText) {
        submitError(ErrorViewModel.ThrowableMessage(title, message))
    }

    /** 内部方法：发送 Toast 消息 */
    private fun emitToast(
        text: AndroidStringText,
        duration: Int = Toast.LENGTH_SHORT
    ) {
        eventViewModel.sendToast(text, duration)
    }

    /** 执行微软登录流程 */
    private fun performMicrosoftLogin(intent: AccountManageIntent.PerformMicrosoftLogin) {
        microsoftLogin(
            context,
            useSystemBrowser = intent.useSystemBrowser,
            toWeb = intent.toWeb,
            toSystemBrowser = intent.toSystemBrowser,
            backToMain = intent.backToMain,
            checkIfInWebScreen = intent.checkIfInWebScreen,
            { onIntent(AccountManageIntent.UpdateMicrosoftLoginOp(it)) },
            showToast = ::emitToast,
            { emitError(it.title, it.message) }
        )
        onIntent(AccountManageIntent.UpdateMicrosoftLoginOp(MicrosoftLoginOperation.None))
    }

    /** 创建离线账号 */
    private fun createLocalAccount(userName: String, userUUID: String?) {
        localLogin(userName, userUUID)
        onIntent(AccountManageIntent.UpdateLocalLoginOp(LocalLoginOperation.None))
    }

    /** 第三方 Yggdrasil 服务器登录 */
    private fun loginWithOtherServer(intent: AccountManageIntent.LoginWithOtherServer) {
        AuthServerHelper(intent.server, intent.email, intent.pass, onSuccess = { account, task ->
            task.updateMessage(androidText(R.string.account_logging_in_saving))
            account.downloadYggdrasil()
            AccountsManager.suspendSaveAccount(account)
        }, onFailed = {
            onIntent(AccountManageIntent.UpdateOtherLoginOp(OtherLoginOperation.OnFailed(it)))
        }).createNewAccount(context) { profiles, select ->
            onIntent(
                AccountManageIntent.UpdateOtherLoginOp(
                    OtherLoginOperation.SelectRole(profiles, select)
                )
            )
        }
    }

    /** 添加自定义验证服务器 */
    private fun addServer(url: String) {
        addOtherServer(url) {
            onIntent(AccountManageIntent.UpdateServerOp(ServerOperation.OnThrowable(it)))
        }
        onIntent(AccountManageIntent.UpdateServerOp(ServerOperation.None))
    }

    private fun deleteServer(server: AuthServer) {
        AccountsManager.deleteAuthServer(server)
        onIntent(AccountManageIntent.UpdateServerOp(ServerOperation.None))
    }

    private fun deleteAccount(account: Account) {
        AccountsManager.deleteAccount(account)
        onIntent(AccountManageIntent.UpdateAccountOp(AccountOperation.None))
    }

    /** 强制刷新账号凭据 */
    private fun refreshAccount(account: Account) {
        AccountsManager.refreshAccount(context, account) { th ->
            onIntent(
                AccountManageIntent.UpdateAccountOp(
                    if (th.isReloginRequired()) {
                        AccountOperation.OnRelogin(account)
                    } else {
                        AccountOperation.OnFailed(th)
                    }
                )
            )
        }
    }

    /** 凭据失效后，使用新密码重新登录外置账号 */
    private fun reloginOtherAccount(intent: AccountManageIntent.ReloginOtherAccount) {
        val account = intent.account
        AuthServerHelper(
            baseUrl = account.otherBaseUrl!!,
            serverName = account.accountType!!,
            email = account.otherAccount!!,
            password = intent.password,
            onSuccess = { acc, task ->
                task.updateMessage(androidText(R.string.account_logging_in_saving))
                acc.downloadYggdrasil()
                AccountsManager.markSessionValidated(acc)
                AccountsManager.suspendSaveAccount(acc)
                onIntent(AccountManageIntent.UpdateAccountOp(AccountOperation.None))
            },
            onFailed = { th ->
                onIntent(
                    AccountManageIntent.UpdateAccountOp(
                        AccountOperation.OnRelogin(account, error = th)
                    )
                )
            }
        ).let { helper ->
            TaskSystem.submitTask(helper.justLogin(context, account))
        }
    }

    // region 衣橱操作

    /** 打开指定账号的衣橱：同步建立以目标账号为基础的可用状态，槽位列表由采集器异步填充 */
    private fun openWardrobe(account: Account) {
        val sameTarget = _wardrobeTarget.value?.uniqueUUID == account.uniqueUUID
        if (sameTarget && _wardrobeUiState.value.defaults.isNotEmpty()) return
        selectedSlotId = null
        _wardrobeTarget.value = account
        _wardrobeUiState.value = WardrobeUiState(account = account)
        if (sameTarget) {
            viewModelScope.launch {
                try {
                    rebuildWardrobeState(AccountsManager.accountsFlow.value, account)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.error(TAG, "Failed to rebuild the wardrobe state", e)
                }
            }
        }
    }

    /** 选中或取消选中衣橱槽位 */
    fun selectSlot(slotId: String) {
        selectedSlotId = if (selectedSlotId == slotId) null else slotId
        updateWardrobeSelection()
    }

    /** 应用当前选中的槽位 */
    fun applySelected() {
        if (applyJob?.isActive == true) return
        val account = _wardrobeUiState.value.account ?: return
        val slot = _wardrobeUiState.value.selectedSlot ?: return
        if (!canApplyWardrobeSlot(account, slot)) return
        if (slot.hd) {
            // 应用高清皮肤前先警告
            _wardrobeUiState.update { it.copy(hdWarning = true) }
            return
        }
        launchApply(account, slot)
    }

    /** 确认高清皮肤警告，继续应用当前选中的槽位 */
    fun confirmHdWarning() {
        if (!_wardrobeUiState.value.hdWarning) return
        _wardrobeUiState.update { it.copy(hdWarning = false) }
        val account = _wardrobeUiState.value.account ?: return
        val slot = _wardrobeUiState.value.selectedSlot ?: return
        if (!canApplyWardrobeSlot(account, slot)) return
        launchApply(account, slot)
    }

    /** 取消高清皮肤警告，不执行任何操作 */
    fun dismissHdWarning() {
        _wardrobeUiState.update { it.copy(hdWarning = false) }
    }

    private fun launchApply(account: Account, slot: WardrobeSlot) {
        if (applyJob?.isActive == true) return
        applyJob = viewModelScope.launch {
            _wardrobeUiState.update { it.copy(applying = true) }
            try {
                val result = applySlot(account, slot)
                when (result.status) {
                    WardrobeApplyStatus.APPLIED -> {
                        markSlotInUse(slot.id)
                        if (account.isMicrosoftAccount()) {
                            emitToast(androidText(R.string.account_change_skin_update_toast))
                        }
                    }
                    WardrobeApplyStatus.REMOTE_APPLIED_LOCAL_SYNC_PENDING -> {
                        emitMirrorPending(result.error)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitApplyError(account, e, isReset = slot.id == WARDROBE_EMPTY_SLOT_ID)
            } finally {
                _wardrobeUiState.update { it.copy(applying = false) }
            }
        }
    }

    private suspend fun applySlot(account: Account, slot: WardrobeSlot): WardrobeApplyResult {
        return when {
            slot.id == WARDROBE_EMPTY_SLOT_ID -> AccountSkinStore.applyEmpty(account)
            slot.group == WardrobeGroup.DEFAULT -> {
                val defaultSkin = DefaultSkins.slots.first { defaultSlotId(slot) == it.id }
                val png = withContext(Dispatchers.IO) {
                    context.assets.open(defaultSkin.assetPath).use { it.readBytes() }
                }
                AccountSkinStore.applyDefault(account, defaultSkin, png)
            }
            account.isMicrosoftAccount() -> {
                // 微软账号应用共享库或他人在线缓存：上传槽位内容与臂型为自己的 ACTIVE
                val png = withContext(Dispatchers.IO) {
                    requireNotNull(slot.file).readBytes()
                }
                AccountSkinStore.applyUpload(account, png, slot.model)
            }
            slot.group == WardrobeGroup.ONLINE -> AccountSkinStore.applyOnline(
                account,
                requireNotNull(slot.ownerAccountId)
            )
            else -> AccountSkinStore.applyLibrary(account, slot.sha256)
        }
    }

    /** 读取新选择的皮肤文件，并打开编辑器 */
    fun onAddSkinPicked(uri: Uri) {
        if (editorJob?.isActive == true) return
        editorJob = viewModelScope.launch {
            try {
                val data = readPickedSkin(uri)
                _wardrobeUiState.update {
                    it.copy(editor = WardrobeEditorState(targetId = null, skin = data))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitImportError(e)
            }
        }
    }

    /** 读取既有库槽位的皮肤文件，并打开编辑器 */
    fun editSlot(slotId: String) {
        if (editorJob?.isActive == true) return
        val slot = _wardrobeUiState.value.library.firstOrNull { it.id == slotId } ?: return
        val file = slot.file ?: return
        editorJob = viewModelScope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    editorData(file, slot.model)
                }
                _wardrobeUiState.update {
                    it.copy(editor = WardrobeEditorState(targetId = slotId, skin = data))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitImportError(e)
            }
        }
    }

    /** 在编辑器中重新选择皮肤文件 */
    fun onEditorSkinPicked(uri: Uri) {
        val current = _wardrobeUiState.value.editor ?: return
        if (current.importing || current.saving) return
        editorJob = viewModelScope.launch {
            _wardrobeUiState.update { it.copy(editor = current.copy(importing = true)) }
            var pendingData: ChangeSkin.ChangeSkinData? = null
            try {
                val data = readPickedSkin(uri)
                pendingData = data
                if (!isActive) return@launch
                val latest = _wardrobeUiState.value.editor?.takeIf { it.targetId == current.targetId }
                if (latest == null) return@launch

                cleanupEditorFile(current.skin.cacheFile)
                _wardrobeUiState.update { state ->
                    state.copy(editor = latest.copy(skin = data, importing = false))
                }
                pendingData = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _wardrobeUiState.update { state ->
                    state.copy(editor = state.editor?.copy(importing = false))
                }
                emitImportError(e)
            } finally {
                pendingData?.let { cleanupEditorFile(it.cacheFile) }
            }
        }
    }

    /** 更新编辑器中的皮肤状态 */
    fun updateEditorSkin(skin: ChangeSkin) {
        val data = skin as? ChangeSkin.ChangeSkinData ?: return
        _wardrobeUiState.update { state ->
            state.copy(editor = state.editor?.copy(skin = data))
        }
    }

    /** 关闭皮肤编辑器 */
    fun dismissEditor() {
        if (_wardrobeUiState.value.editor?.saving == true) return
        editorJob?.cancel()
        cleanupEditorFile(_wardrobeUiState.value.editor)
        _wardrobeUiState.update { it.copy(editor = null) }
    }

    /** 保存编辑器中的皮肤 */
    fun confirmEditor() {
        val editor = _wardrobeUiState.value.editor ?: return
        if (editor.saving || editor.importing) return
        val account = _wardrobeUiState.value.account ?: return
        val wasInUse = editor.targetId?.let { target ->
            _wardrobeUiState.value.library.firstOrNull { it.id == target }?.inUse
        } == true

        editorJob = viewModelScope.launch {
            _wardrobeUiState.update { it.copy(editor = editor.copy(saving = true)) }
            val saved = try {
                saveEditor(editor, account.uniqueUUID)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is WardrobeHashCollisionException) {
                    emitError(
                        androidText(R.string.generic_warning),
                        androidText(R.string.wardrobe_duplicate)
                    )
                } else {
                    emitImportError(e)
                }
                _wardrobeUiState.update { state ->
                    state.copy(editor = state.editor?.copy(saving = false))
                }
                return@launch
            }

            // 新增导入的内容已存在时复用已有条目，并以 Toast 告知
            if (editor.targetId == null && saved.type != WardrobeImportType.IMPORTED) {
                emitToast(androidText(R.string.wardrobe_duplicate))
            }
            selectedSlotId = entrySlotId(saved.entry)
            updateWardrobeSelection()
            cleanupEditorFile(editor)
            _wardrobeUiState.update { it.copy(editor = null) }

            if (wasInUse) {
                try {
                    val result = AccountSkinStore.applyLibrary(account, saved.entry.sha256)
                    if (result.status == WardrobeApplyStatus.REMOTE_APPLIED_LOCAL_SYNC_PENDING) {
                        emitMirrorPending(result.error)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    emitApplyError(account, e)
                }
            }
        }
    }

    private suspend fun saveEditor(
        editor: WardrobeEditorState,
        editingAccountId: String
    ): WardrobeImportResult {
        val file = editor.skin.cacheFile
        val model = editor.skin.data.getModelTypeNullable() ?: SkinModelType.NONE
        val targetId = editor.targetId
        if (targetId == null) {
            return AccountSkinStore.importSkin(file, model)
        }

        val updated = withContext(Dispatchers.IO) {
            AccountSkinStore.replaceSkin(
                targetId,
                file.readBytes(),
                model,
                editingAccountId = editingAccountId
            )
        }
        return WardrobeImportResult(updated, WardrobeImportType.IMPORTED)
    }

    /** 计算删除影响范围，并打开删除确认弹窗 */
    fun requestDelete(slotId: String) {
        if (deleteJob?.isActive == true) return
        val slot = _wardrobeUiState.value.library.firstOrNull { it.id == slotId } ?: return
        deleteJob = viewModelScope.launch {
            try {
                val plan = AccountSkinStore.createDeletionPlan(slot.sha256, AccountsManager.accountsFlow.value)
                _wardrobeUiState.update {
                    it.copy(deletion = WardrobeDeleteState(slot, plan.accounts))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitLocalError(e)
            }
        }
    }

    /** 执行皮肤删除 */
    fun confirmDelete() {
        val deletion = _wardrobeUiState.value.deletion ?: return
        if (deletion.deleting) return
        deleteJob = viewModelScope.launch {
            _wardrobeUiState.update { it.copy(deletion = deletion.copy(deleting = true)) }
            try {
                val result = AccountSkinStore.deleteSkin(deletion.slot.sha256, AccountsManager.accountsFlow.value)
                if (result.libraryDeleted) {
                    if (selectedSlotId == deletion.slot.id) selectedSlotId = null
                    _wardrobeUiState.update { it.copy(deletion = null) }
                } else {
                    // 解绑或删除失败时存储层已回滚，仅提示底层错误
                    _wardrobeUiState.update { it.copy(deletion = null) }
                    (result.error ?: result.failedAccounts.firstOrNull()?.error)?.let { error ->
                        emitLocalError(error)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _wardrobeUiState.update { state ->
                    state.copy(deletion = state.deletion?.copy(deleting = false))
                }
                emitLocalError(e)
            }
        }
    }

    /** 关闭删除确认弹窗 */
    fun dismissDelete() {
        if (_wardrobeUiState.value.deletion?.deleting == true) return
        _wardrobeUiState.update { it.copy(deletion = null) }
    }

    private suspend fun readPickedSkin(uri: Uri): ChangeSkin.ChangeSkinData {
        return withContext(Dispatchers.IO) {
            val file = File(PathManager.DIR_IMAGE_CACHE, "wardrobe_pick_${UUID.randomUUID()}.png")
            try {
                context.copyLocalFile(uri, file)
                editorData(file)
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }
    }

    private fun editorData(
        file: File,
        configuredModel: SkinModelType? = null
    ): ChangeSkin.ChangeSkinData {
        val validated = validateSkinPng(file.readBytes())
        val data = when (validated.type) {
            SkinType.Classic -> ChangeSkin.SkinModel.Rejected
            SkinType.DualLayer -> {
                val model = configuredModel ?: if (validated.isSlim) {
                    SkinModelType.ALEX
                } else {
                    SkinModelType.STEVE
                }
                ChangeSkin.SkinModel.Model(model)
            }
            SkinType.Invalid -> throw InvalidSkinException("Invalid skin")
        }
        return ChangeSkin.ChangeSkinData(file, data)
    }

    private suspend fun rebuildWardrobeState(accounts: List<Account>, target: Account?) {
        if (target == null) return
        val account = accounts.firstOrNull { it.uniqueUUID == target.uniqueUUID }
        // 存储读取可能遇到损坏文件，失败时降级为空状态并等待下一次修订重试
        val usage = withContext(Dispatchers.IO) {
            account?.let { acc ->
                runCatching {
                    AccountSkinStore.currentUsage(acc)
                }.onFailure {
                    Logger.error(TAG, "Failed to resolve the skin usage: ${acc.username}", it)
                }.getOrNull()
            } ?: AccountSkinUsage.Empty
        }
        val currentSkin = withContext(Dispatchers.IO) {
            account?.let { acc ->
                runCatching {
                    AccountSkinStore.currentSkin(acc)
                }.onFailure {
                    Logger.error(TAG, "Failed to resolve the current skin: ${acc.username}", it)
                }.getOrNull()
            }
        }
        currentSkinSnapshot = currentSkin
        val emptySlot = account?.let {
            WardrobeSlot(
                id = WARDROBE_EMPTY_SLOT_ID,
                sha256 = DefaultSkins.emptySlot.sha256,
                model = DefaultSkins.emptySlot.model,
                group = WardrobeGroup.LIBRARY,
                assetPath = DefaultSkins.emptySlot.assetPath,
                displayName = DefaultSkins.emptySlot.id,
                inUse = usage is AccountSkinUsage.Empty
            )
        }
        val defaults = DefaultSkins.slots.map { skin -> skin.toSlot(usage) }
        val library = withContext(Dispatchers.IO) {
            runCatching { AccountSkinStore.listLibrary().map { entry -> entry.toSlot(usage) } }
                .onFailure { Logger.error(TAG, "Failed to list the skin library", it) }
                .getOrDefault(emptyList())
        }
        val online = withContext(Dispatchers.IO) {
            runCatching { AccountSkinStore.listOnlineSkins(accounts).map { entry -> entry.toSlot(usage) } }
                .onFailure { Logger.error(TAG, "Failed to list online skins", it) }
                .getOrDefault(emptyList())
        }
        val allSlots = buildList {
            emptySlot?.let(::add)
            addAll(library)
            addAll(online)
            addAll(defaults)
        }
        val selected = allSlots.firstOrNull { it.id == selectedSlotId }
        if (selectedSlotId != null && selected == null) selectedSlotId = null

        _wardrobeUiState.update { state ->
            state.copy(
                account = account,
                library = library,
                defaults = defaults,
                online = online,
                emptySlot = emptySlot,
                selectedSlot = selected,
                selectedSlotAllowed = account?.let { current ->
                    selected?.let { canApplyWardrobeSlot(current, it) }
                } == true,
                preview = previewFor(selected, currentSkin)
            )
        }
    }

    private fun markSlotInUse(slotId: String) {
        _wardrobeUiState.update { state ->
            state.copy(
                library = state.library.map { it.copy(inUse = it.id == slotId) },
                defaults = state.defaults.map { it.copy(inUse = it.id == slotId) },
                online = state.online.map { it.copy(inUse = it.id == slotId) },
                emptySlot = state.emptySlot?.copy(inUse = slotId == WARDROBE_EMPTY_SLOT_ID),
                selectedSlot = state.selectedSlot?.let { selected ->
                    selected.copy(inUse = selected.id == slotId)
                },
                selectedSlotAllowed = state.selectedSlot?.let { selected ->
                    state.account?.let { canApplyWardrobeSlot(it, selected) }
                } == true
            )
        }
    }

    private fun updateWardrobeSelection() {
        _wardrobeUiState.update { state ->
            val selected = buildList {
                state.emptySlot?.let(::add)
                addAll(state.library)
                addAll(state.defaults)
                addAll(state.online)
            }.firstOrNull { it.id == selectedSlotId }
            state.copy(
                selectedSlot = selected,
                selectedSlotAllowed = state.account?.let { account ->
                    selected?.let { canApplyWardrobeSlot(account, it) }
                } == true,
                preview = previewFor(selected, null)
            )
        }
    }

    private fun previewFor(
        selected: WardrobeSlot?,
        current: ResolvedAccountSkin?
    ): WardrobePreview {
        if (selected != null) {
            return WardrobePreview(selected.model, selected.file, selected.assetPath)
        }
        // 未选中槽位时展示账号当前皮肤；复用已解析快照，避免在主线程读取皮肤文件
        val resolved = current ?: currentSkinSnapshot
        return WardrobePreview(
            model = resolved?.model ?: SkinModelType.NONE,
            bytes = resolved?.bytes
        )
    }

    private fun WardrobeEntry.toSlot(usage: AccountSkinUsage): WardrobeSlot {
        val usedByLibrary = (usage as? AccountSkinUsage.Library)?.let {
            it.hash == sha256 && !it.isDefault
        } == true
        return WardrobeSlot(
            id = defaultSkinId?.let { "default:$it" } ?: sha256,
            sha256 = sha256,
            model = config.model.toSkinModelType(),
            group = if (defaultSkinId != null) WardrobeGroup.DEFAULT else WardrobeGroup.LIBRARY,
            file = skinFile,
            displayName = defaultSkinId,
            hd = config.hd,
            inUse = usedByLibrary
        )
    }

    private fun DefaultSkin.toSlot(usage: AccountSkinUsage): WardrobeSlot {
        val inUse = when (usage) {
            is AccountSkinUsage.Library -> usage.isDefault && usage.hash == sha256
            is AccountSkinUsage.Online -> usage.isDefault && usage.hash == sha256
            AccountSkinUsage.Empty -> false
        }
        return WardrobeSlot(
            id = "default:$id",
            sha256 = sha256,
            model = model,
            group = WardrobeGroup.DEFAULT,
            assetPath = assetPath,
            displayName = id,
            inUse = inUse
        )
    }

    private fun OwnedOnlineSkin.toSlot(usage: AccountSkinUsage): WardrobeSlot {
        val config = entry.config
        val inUse = (usage as? AccountSkinUsage.Online)?.let {
            it.ownerAccountUniqueUUID == owner.uniqueUUID && !it.isDefault
        } == true
        return WardrobeSlot(
            id = "online:${owner.uniqueUUID}",
            sha256 = config.hash,
            model = config.model.toSkinModelType(),
            group = WardrobeGroup.ONLINE,
            file = entry.skinFile,
            displayName = owner.username,
            ownerAccountId = owner.uniqueUUID,
            ownerName = owner.username,
            hd = config.hd,
            inUse = inUse
        )
    }

    private fun entrySlotId(entry: WardrobeEntry): String {
        val defaultId = entry.defaultSkinId ?: DefaultSkins.findByHash(entry.sha256)?.id
        return if (defaultId != null) "default:$defaultId" else entry.sha256
    }

    private fun defaultSlotId(slot: WardrobeSlot): String =
        slot.displayName ?: slot.id.removePrefix("default:")

    private fun cleanupEditorFile(editor: WardrobeEditorState?) {
        cleanupEditorFile(editor?.skin?.cacheFile)
    }

    private fun cleanupEditorFile(file: File?) {
        if (file?.name?.startsWith("wardrobe_pick_") == true) file.delete()
    }

    private fun emitImportError(throwable: Throwable) {
        if (throwable is InvalidSkinException) {
            emitError(
                androidText(R.string.generic_warning),
                androidText(R.string.account_change_skin_invalid)
            )
        } else {
            emitError(
                androidText(R.string.account_change_skin_failed_to_import),
                androidText(throwable.getMessageOrToString())
            )
        }
    }

    private fun emitApplyError(
        account: Account,
        throwable: Throwable,
        isReset: Boolean = false
    ) {
        if (throwable.isReloginRequired() && account.isMicrosoftAccount()) {
            onIntent(AccountManageIntent.UpdateAccountOp(AccountOperation.OnRelogin(account)))
            return
        }
        if (throwable is InvalidSkinException) {
            emitError(
                androidText(R.string.generic_warning),
                androidText(R.string.account_change_skin_invalid)
            )
            return
        }

        val title = when {
            throwable is KtorResponseException && isReset -> {
                androidText(R.string.wardrobe_apply_failed)
            }
            throwable is KtorResponseException && account.isMicrosoftAccount() -> {
                androidText(
                    R.string.account_change_skin_failed_to_upload,
                    throwable.response.status.value
                )
            }
            account.isLocalAccount() -> androidText(R.string.error_import_image)
            else -> androidText(R.string.generic_error)
        }
        val message = when {
            throwable is KtorResponseException && account.isMicrosoftAccount() -> throwable.toLocal()
            account.isLocalAccount() -> androidText(throwable.getMessageOrToString())
            else -> accountErrorText(throwable)
        }
        emitError(title, message)
    }

    private fun emitMirrorPending(error: Throwable?) {
        emitError(
            androidText(R.string.account_logging_in_failed),
            error?.let(::accountErrorText)
                ?: androidText(R.string.wardrobe_remote_applied_mirror_failed)
        )
    }

    private fun emitLocalError(throwable: Throwable) {
        emitError(
            androidText(R.string.error_import_image),
            androidText(throwable.getMessageOrToString())
        )
    }

    override fun onCleared() {
        editorJob?.cancel()
        cleanupEditorFile(_wardrobeUiState.value.editor)
    }

    // endregion

    /**
     * 将多种异常类型统一转化为用户可读的本地化字符串。
     *
     * @param th 捕获的异常
     * @return 格式化后的错误提示
     */
    fun formatAccountError(th: Throwable): AndroidStringText = accountErrorText(th)
}
