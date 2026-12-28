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

import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.accountErrorText
import com.movtery.zalithlauncher.game.account.authServerName
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.isReloginRequired
import com.movtery.zalithlauncher.game.account.wardrobe.cape.AccountCapeStore
import com.movtery.zalithlauncher.game.account.wardrobe.cape.AccountCapeUsage
import com.movtery.zalithlauncher.game.account.wardrobe.shared.WardrobeApplyStatus
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.screens.content.account.WARDROBE_EMPTY_CAPE_SLOT_ID
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeCapeSlot
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeCapeUiState
import com.movtery.zalithlauncher.ui.screens.content.account.canApplyWardrobeCape
import com.movtery.zalithlauncher.ui.screens.content.account.sortWardrobeAuthCapeSlots
import com.movtery.zalithlauncher.ui.screens.content.account.sortWardrobeCapeSlots
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.network.toLocal
import com.movtery.zalithlauncher.utils.string.getMessageOrToString
import io.ktor.client.plugins.ResponseException as KtorResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "WardrobeCapeViewModel"

class WardrobeCapeViewModel(
    private val scope: CoroutineScope,
    private val eventViewModel: EventViewModel,
    private val submitError: (ErrorViewModel.ThrowableMessage) -> Unit,
    private val onReloginRequired: (Account) -> Unit
) {
    private val _uiState = MutableStateFlow(WardrobeCapeUiState())
    val uiState: StateFlow<WardrobeCapeUiState> = _uiState.asStateFlow()

    private var selectedCapeSlotId: String? = null
    private var applyJob: Job? = null

    fun openFor(account: Account) {
        selectedCapeSlotId = null
        _uiState.value = WardrobeCapeUiState(account = account)
    }

    /** 切换分区时清空选中 */
    fun clearSelection() {
        selectedCapeSlotId = null
        updateSelection()
    }

    suspend fun rebuild(accounts: List<Account>, target: Account?) {
        if (target == null) return
        val account = accounts.firstOrNull { it.uniqueUUID == target.uniqueUUID }
        val capeUsage = withContext(Dispatchers.IO) {
            account?.let { acc ->
                runCatching {
                    AccountCapeStore.currentUsage(acc)
                }.onFailure {
                    Logger.error(TAG, "Failed to resolve the cape usage: ${acc.username}", it)
                }.getOrNull()
            } ?: AccountCapeUsage.Empty
        }
        val capeSlots = withContext(Dispatchers.IO) {
            runCatching {
                buildList {
                    account?.let {
                        add(
                            WardrobeCapeSlot(
                                id = WARDROBE_EMPTY_CAPE_SLOT_ID,
                                alias = "",
                                hash = "",
                                textureFile = null,
                                inUse = capeUsage is AccountCapeUsage.Empty
                            )
                        )
                    }
                    AccountCapeStore.listOnlineCapes(accounts).forEach { owned ->
                        add(
                            WardrobeCapeSlot(
                                id = owned.id,
                                alias = owned.alias,
                                hash = owned.hash,
                                textureFile = owned.textureFile,
                                ownedByCurrent = account != null &&
                                        owned.owners.any { it.uniqueUUID == account.uniqueUUID },
                                inUse = (capeUsage as? AccountCapeUsage.Cape)?.id == owned.id,
                                hd = owned.hd
                            )
                        )
                    }
                }
            }.onFailure {
                Logger.error(TAG, "Failed to list online capes", it)
            }.getOrDefault(emptyList())
        }
        // 可选槽位优先，同层按官方编年序
        val sortedCapeSlots = sortWardrobeCapeSlots(capeSlots, account)
        // 认证披风单独分组：alias 承载属主用户名，服务器名取认证账号的认证服务器名
        val authCapes = withContext(Dispatchers.IO) {
            runCatching {
                AccountCapeStore.listAuthCapes(accounts)
            }.onFailure {
                Logger.error(TAG, "Failed to list auth capes", it)
            }.getOrDefault(emptyList())
        }
        val authSlots = sortWardrobeAuthCapeSlots(
            authCapes.map { owned ->
                WardrobeCapeSlot(
                    id = owned.id,
                    // 认证披风没有官方别名，展示名由属主与服务器名承担
                    alias = "",
                    hash = owned.hash,
                    textureFile = owned.textureFile,
                    ownedByCurrent = account != null &&
                            owned.owner.uniqueUUID == account.uniqueUUID,
                    inUse = (capeUsage as? AccountCapeUsage.Cape)?.id == owned.id,
                    hd = owned.hd,
                    ownerName = owned.owner.username,
                    serverName = owned.owner.authServerName
                )
            }
        )
        val hasCapes = account?.isMicrosoftAccount() == true ||
            sortedCapeSlots.any { it.id != WARDROBE_EMPTY_CAPE_SLOT_ID } ||
            authSlots.isNotEmpty()
        val allSlots = sortedCapeSlots + authSlots
        val selected = allSlots.firstOrNull { it.id == selectedCapeSlotId }
        if (selectedCapeSlotId != null && selected == null) selectedCapeSlotId = null

        _uiState.update { state ->
            state.copy(
                account = account,
                capes = sortedCapeSlots,
                authCapes = authSlots,
                hasCapes = hasCapes,
                selectedCapeSlot = selected,
                selectedCapeAllowed = account?.let { current ->
                    selected?.let { canApplyWardrobeCape(current, it) }
                } == true,
                previewShowCape = selected?.id != WARDROBE_EMPTY_CAPE_SLOT_ID,
                previewCapeFile = selected?.textureFile
            )
        }
    }

    /** 选中或取消选中披风槽位 */
    fun selectCapeSlot(slotId: String) {
        selectedCapeSlotId = if (selectedCapeSlotId == slotId) null else slotId
        updateSelection()
    }

    /** 应用当前选中的披风槽位 */
    fun applySelectedCape() {
        if (applyJob?.isActive == true) return
        val account = _uiState.value.account ?: return
        val slot = _uiState.value.selectedCapeSlot ?: return
        if (!canApplyWardrobeCape(account, slot)) return
        if (slot.hd) {
            // 应用高清披风前先警告
            _uiState.update { it.copy(hdWarning = true) }
            return
        }
        launchApply(account, slot)
    }

    /** 确认高清披风警告，继续应用当前选中的槽位 */
    fun confirmHdWarning() {
        if (!_uiState.value.hdWarning) return
        _uiState.update { it.copy(hdWarning = false) }
        val account = _uiState.value.account ?: return
        val slot = _uiState.value.selectedCapeSlot ?: return
        if (!canApplyWardrobeCape(account, slot)) return
        launchApply(account, slot)
    }

    /** 取消高清披风警告，不执行任何操作 */
    fun dismissHdWarning() {
        _uiState.update { it.copy(hdWarning = false) }
    }

    private fun launchApply(account: Account, slot: WardrobeCapeSlot) {
        if (applyJob?.isActive == true) return
        applyJob = scope.launch {
            _uiState.update { it.copy(applying = true) }
            try {
                val result = when {
                    slot.id == WARDROBE_EMPTY_CAPE_SLOT_ID -> AccountCapeStore.applyEmpty(account)
                    account.isLocalAccount() -> AccountCapeStore.applyOffline(account, slot.id)
                    account.isMicrosoftAccount() -> AccountCapeStore.applyMicrosoft(account, slot.id)
                    else -> throw IllegalStateException("This account type cannot apply capes")
                }
                when (result.status) {
                    WardrobeApplyStatus.APPLIED -> {
                        markCapeSlotInUse(slot.id)
                        if (account.isMicrosoftAccount()) {
                            emitToast(androidText(R.string.wardrobe_cape_update_toast))
                        }
                    }
                    WardrobeApplyStatus.REMOTE_APPLIED_LOCAL_SYNC_PENDING -> {
                        emitMirrorPending(result.error)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitApplyError(account, e, isReset = slot.id == WARDROBE_EMPTY_CAPE_SLOT_ID)
            } finally {
                _uiState.update { it.copy(applying = false) }
            }
        }
    }

    private fun markCapeSlotInUse(slotId: String) {
        _uiState.update { state ->
            state.copy(
                capes = state.capes.map { it.copy(inUse = it.id == slotId) },
                authCapes = state.authCapes.map { it.copy(inUse = it.id == slotId) },
                selectedCapeSlot = state.selectedCapeSlot?.copy(inUse = true),
                selectedCapeAllowed = false
            )
        }
    }

    private fun updateSelection() {
        _uiState.update { state ->
            val selected = (state.capes + state.authCapes).firstOrNull { it.id == selectedCapeSlotId }
            state.copy(
                selectedCapeSlot = selected,
                selectedCapeAllowed = state.account?.let { account ->
                    selected?.let { canApplyWardrobeCape(account, it) }
                } == true,
                previewShowCape = selected?.id != WARDROBE_EMPTY_CAPE_SLOT_ID,
                previewCapeFile = selected?.textureFile
            )
        }
    }

    private fun emitToast(text: AndroidStringText, duration: Int = android.widget.Toast.LENGTH_SHORT) {
        eventViewModel.sendToast(text, duration)
    }

    private fun emitError(title: AndroidStringText, message: AndroidStringText) {
        submitError(ErrorViewModel.ThrowableMessage(title, message))
    }

    private fun emitApplyError(
        account: Account,
        throwable: Throwable,
        isReset: Boolean = false
    ) {
        if (throwable.isReloginRequired() && account.isMicrosoftAccount()) {
            onReloginRequired(account)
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
}
