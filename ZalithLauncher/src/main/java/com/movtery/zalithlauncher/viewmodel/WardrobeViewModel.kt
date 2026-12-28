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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.wardrobe.cape.AccountCapeStore
import com.movtery.zalithlauncher.game.account.wardrobe.skin.AccountSkinStore
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeCabinet
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeShellUiState
import com.movtery.zalithlauncher.utils.logging.Logger
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine as kotlinxCombine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "WardrobeViewModel"

/** 衣橱跨域事件 */
sealed interface WardrobeEvent {
    /** 凭据不可恢复，需要微软重新登录 */
    data class ReloginRequired(val account: Account) : WardrobeEvent
}

@HiltViewModel(assistedFactory = WardrobeViewModel.Factory::class)
class WardrobeViewModel @AssistedInject constructor(
    @Assisted private val eventViewModel: EventViewModel,
    @Assisted private val submitError: (ErrorViewModel.ThrowableMessage) -> Unit,
    @ApplicationContext context: Context
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(
            eventViewModel: EventViewModel,
            submitError: (ErrorViewModel.ThrowableMessage) -> Unit
        ): WardrobeViewModel
    }

    val skins = WardrobeSkinViewModel(viewModelScope, context, eventViewModel, submitError, ::emitRelogin)
    val capes = WardrobeCapeViewModel(viewModelScope, eventViewModel, submitError, ::emitRelogin)

    private val _wardrobeTarget = MutableStateFlow<Account?>(null)
    /** 衣橱目标账号 */
    val wardrobeTarget: StateFlow<Account?> = _wardrobeTarget.asStateFlow()

    private val _shellUiState = MutableStateFlow(WardrobeShellUiState())
    /** 衣橱装配状态流 */
    val shellUiState: StateFlow<WardrobeShellUiState> = _shellUiState.asStateFlow()

    private val _events = MutableSharedFlow<WardrobeEvent>(extraBufferCapacity = 1)
    /** 需要界面继续处理的跨域事件 */
    val events: SharedFlow<WardrobeEvent> = _events.asSharedFlow()

    private var cabinet: WardrobeCabinet = WardrobeCabinet.SKIN

    init {
        viewModelScope.launch {
            kotlinxCombine(
                AccountsManager.accountsFlow,
                AccountSkinStore.revision,
                AccountCapeStore.revision,
                _wardrobeTarget
            ) { accounts, _, _, target ->
                accounts to target
            }.collect { (accounts, target) ->
                try {
                    skins.rebuild(accounts, target)
                    capes.rebuild(accounts, target)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 重建失败时保留上一次状态，等待下一个修订号重试
                    Logger.error(TAG, "Failed to rebuild the wardrobe state", e)
                }
            }
        }

        viewModelScope.launch {
            kotlinxCombine(
                skins.uiState,
                capes.uiState
            ) { skinState, capeState ->
                skinState.preview.copy(
                    capeFile = capeState.previewCapeFile,
                    showCape = capeState.previewShowCape
                ) to capeState.hasCapes
            }.collect { (preview, hasCapes) ->
                if (!hasCapes && cabinet == WardrobeCabinet.CAPE) {
                    cabinet = WardrobeCabinet.SKIN
                }
                _shellUiState.update { state ->
                    state.copy(
                        preview = preview,
                        cabinet = cabinet,
                        hasCapes = hasCapes
                    )
                }
            }
        }
    }

    /** 打开指定账号的衣橱 */
    fun openWardrobe(account: Account) {
        val sameTarget = _wardrobeTarget.value?.uniqueUUID == account.uniqueUUID
        if (sameTarget && skins.uiState.value.defaults.isNotEmpty()) return
        cabinet = WardrobeCabinet.SKIN
        skins.openFor(account)
        capes.openFor(account)
        _wardrobeTarget.value = account
        _shellUiState.value = WardrobeShellUiState(
            account = account,
            initialized = true
        )
        if (sameTarget) {
            // 状态未就绪（上次重建失败）时，重置后必须主动重建一次
            viewModelScope.launch {
                try {
                    val accounts = AccountsManager.accountsFlow.value
                    skins.rebuild(accounts, account)
                    capes.rebuild(accounts, account)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.error(TAG, "Failed to rebuild the wardrobe state", e)
                }
            }
        }
    }

    /** 切换衣橱展示分区 */
    fun selectCabinet(target: WardrobeCabinet) {
        if (cabinet == target) return
        cabinet = target
        // 切换时清空全部选中
        skins.clearSelection()
        capes.clearSelection()
        _shellUiState.update { it.copy(cabinet = target) }
    }

    /** 应用当前分区的选中槽位 */
    fun applyCurrentSelection() {
        when (cabinet) {
            WardrobeCabinet.SKIN -> skins.applySelected()
            WardrobeCabinet.CAPE -> capes.applySelectedCape()
        }
    }

    private fun emitRelogin(account: Account) {
        _events.tryEmit(WardrobeEvent.ReloginRequired(account))
    }

    override fun onCleared() {
        skins.onCleared()
    }
}
