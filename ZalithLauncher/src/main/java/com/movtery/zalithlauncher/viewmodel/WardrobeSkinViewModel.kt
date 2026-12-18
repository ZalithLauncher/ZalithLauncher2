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
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.context.copyLocalFile
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.accountErrorText
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.isReloginRequired
import com.movtery.zalithlauncher.game.account.wardrobe.shared.WardrobeApplyResult
import com.movtery.zalithlauncher.game.account.wardrobe.shared.WardrobeApplyStatus
import com.movtery.zalithlauncher.game.account.wardrobe.skin.AccountSkinStore
import com.movtery.zalithlauncher.game.account.wardrobe.skin.AccountSkinUsage
import com.movtery.zalithlauncher.game.account.wardrobe.skin.DefaultSkin
import com.movtery.zalithlauncher.game.account.wardrobe.skin.DefaultSkins
import com.movtery.zalithlauncher.game.account.wardrobe.skin.InvalidSkinException
import com.movtery.zalithlauncher.game.account.wardrobe.skin.OwnedOnlineSkin
import com.movtery.zalithlauncher.game.account.wardrobe.skin.ResolvedAccountSkin
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinModelType
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinType
import com.movtery.zalithlauncher.game.account.wardrobe.skin.WardrobeEntry
import com.movtery.zalithlauncher.game.account.wardrobe.skin.WardrobeHashCollisionException
import com.movtery.zalithlauncher.game.account.wardrobe.skin.WardrobeImportResult
import com.movtery.zalithlauncher.game.account.wardrobe.skin.WardrobeImportType
import com.movtery.zalithlauncher.game.account.wardrobe.skin.toSkinModelType
import com.movtery.zalithlauncher.game.account.wardrobe.skin.validateSkinPng
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.screens.content.account.ChangeSkin
import com.movtery.zalithlauncher.ui.screens.content.account.WARDROBE_EMPTY_SLOT_ID
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeDeleteState
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeEditorState
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeGroup
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobePreview
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeSkinUiState
import com.movtery.zalithlauncher.ui.screens.content.account.WardrobeSlot
import com.movtery.zalithlauncher.ui.screens.content.account.canApplyWardrobeSlot
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.network.toLocal
import com.movtery.zalithlauncher.utils.string.getMessageOrToString
import io.ktor.client.plugins.ResponseException as KtorResponseException
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "WardrobeSkinViewModel"

class WardrobeSkinViewModel(
    private val scope: CoroutineScope,
    private val context: Context,
    private val eventViewModel: EventViewModel,
    private val submitError: (ErrorViewModel.ThrowableMessage) -> Unit,
    private val onReloginRequired: (Account) -> Unit
) {
    private val _uiState = MutableStateFlow(WardrobeSkinUiState())
    val uiState: StateFlow<WardrobeSkinUiState> = _uiState.asStateFlow()

    private var selectedSlotId: String? = null
    private var applyJob: Job? = null
    private var editorJob: Job? = null
    private var deleteJob: Job? = null
    // 最近一次在 IO 线程解析的账号当前皮肤，供主线程回退预览复用
    private var currentSkinSnapshot: ResolvedAccountSkin? = null

    fun openFor(account: Account) {
        selectedSlotId = null
        _uiState.value = WardrobeSkinUiState(account = account)
    }

    /** 切换分区时清空选中 */
    fun clearSelection() {
        selectedSlotId = null
        updateWardrobeSelection()
    }

    suspend fun rebuild(accounts: List<Account>, target: Account?) {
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
                sha256 = DefaultSkins.emptySlot.defaultVariant.sha256,
                model = DefaultSkins.emptySlot.defaultModel,
                group = WardrobeGroup.LIBRARY,
                assetPath = DefaultSkins.emptySlot.defaultVariant.assetPath,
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

        _uiState.update { state ->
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

    /** 选中或取消选中衣橱槽位 */
    fun selectSlot(slotId: String) {
        selectedSlotId = if (selectedSlotId == slotId) null else slotId
        updateWardrobeSelection()
    }

    /** 更新默认皮肤的臂型选择 */
    fun setDefaultSkinModel(slotId: String, model: SkinModelType) {
        scope.launch {
            runCatching {
                AccountSkinStore.setDefaultSkinModel(slotId.removePrefix("default:"), model)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                Logger.error(TAG, "Failed to update the default skin model: $slotId", e)
                emitError(
                    androidText(R.string.generic_error),
                    androidText(e.getMessageOrToString())
                )
            }
        }
    }

    /** 应用当前选中的槽位 */
    fun applySelected() {
        if (applyJob?.isActive == true) return
        val account = _uiState.value.account ?: return
        val slot = _uiState.value.selectedSlot ?: return
        if (!canApplyWardrobeSlot(account, slot)) return
        if (slot.hd) {
            // 应用高清皮肤前先警告
            _uiState.update { it.copy(hdWarning = true) }
            return
        }
        launchApply(account, slot)
    }

    /** 确认高清皮肤警告，继续应用当前选中的槽位 */
    fun confirmHdWarning() {
        if (!_uiState.value.hdWarning) return
        _uiState.update { it.copy(hdWarning = false) }
        val account = _uiState.value.account ?: return
        val slot = _uiState.value.selectedSlot ?: return
        if (!canApplyWardrobeSlot(account, slot)) return
        launchApply(account, slot)
    }

    /** 取消高清皮肤警告，不执行任何操作 */
    fun dismissHdWarning() {
        _uiState.update { it.copy(hdWarning = false) }
    }

    private fun launchApply(account: Account, slot: WardrobeSlot) {
        if (applyJob?.isActive == true) return
        applyJob = scope.launch {
            _uiState.update { it.copy(applying = true) }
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
                _uiState.update { it.copy(applying = false) }
            }
        }
    }

    private suspend fun applySlot(account: Account, slot: WardrobeSlot): WardrobeApplyResult {
        return when {
            slot.id == WARDROBE_EMPTY_SLOT_ID -> AccountSkinStore.applyEmpty(account)
            slot.group == WardrobeGroup.DEFAULT -> {
                val defaultSkin = DefaultSkins.slots.first { defaultSlotId(slot) == it.id }
                val png = withContext(Dispatchers.IO) {
                    context.assets.open(requireNotNull(slot.assetPath)).use { it.readBytes() }
                }
                AccountSkinStore.applyDefault(account, defaultSkin, slot.model, png)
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

    private fun markSlotInUse(slotId: String) {
        _uiState.update { state ->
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

    /** 导入选取的皮肤图片：校验后打开编辑器 */
    fun onAddSkinPicked(uri: Uri) {
        if (editorJob?.isActive == true) return
        editorJob = scope.launch {
            try {
                val data = readPickedSkin(uri)
                _uiState.update {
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
        val slot = _uiState.value.library.firstOrNull { it.id == slotId } ?: return
        val file = slot.file ?: return
        editorJob = scope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    editorData(file, slot.model)
                }
                _uiState.update {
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
        val current = _uiState.value.editor ?: return
        if (current.importing || current.saving) return
        editorJob = scope.launch {
            _uiState.update { it.copy(editor = current.copy(importing = true)) }
            var pendingData: ChangeSkin.ChangeSkinData? = null
            try {
                val data = readPickedSkin(uri)
                pendingData = data
                if (!isActive) return@launch
                val latest = _uiState.value.editor?.takeIf { it.targetId == current.targetId }
                if (latest == null) return@launch

                cleanupEditorFile(current.skin.cacheFile)
                _uiState.update { state ->
                    state.copy(editor = latest.copy(skin = data, importing = false))
                }
                pendingData = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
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
        _uiState.update { state ->
            state.copy(editor = state.editor?.copy(skin = data))
        }
    }

    /** 关闭皮肤编辑器 */
    fun dismissEditor() {
        if (_uiState.value.editor?.saving == true) return
        editorJob?.cancel()
        cleanupEditorFile(_uiState.value.editor)
        _uiState.update { it.copy(editor = null) }
    }

    /** 保存编辑器中的皮肤 */
    fun confirmEditor() {
        val editor = _uiState.value.editor ?: return
        if (editor.saving || editor.importing) return
        val account = _uiState.value.account ?: return
        val wasInUse = editor.targetId?.let { target ->
            _uiState.value.library.firstOrNull { it.id == target }?.inUse
        } == true

        editorJob = scope.launch {
            _uiState.update { it.copy(editor = editor.copy(saving = true)) }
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
                _uiState.update { state ->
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
            _uiState.update { it.copy(editor = null) }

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
        val slot = _uiState.value.library.firstOrNull { it.id == slotId } ?: return
        deleteJob = scope.launch {
            try {
                val plan = AccountSkinStore.createDeletionPlan(slot.sha256, AccountsManager.accountsFlow.value)
                _uiState.update {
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
        val deletion = _uiState.value.deletion ?: return
        if (deletion.deleting) return
        deleteJob = scope.launch {
            _uiState.update { it.copy(deletion = deletion.copy(deleting = true)) }
            try {
                val result = AccountSkinStore.deleteSkin(deletion.slot.sha256, AccountsManager.accountsFlow.value)
                if (result.libraryDeleted) {
                    if (selectedSlotId == deletion.slot.id) selectedSlotId = null
                    _uiState.update { it.copy(deletion = null) }
                } else {
                    // 解绑或删除失败时存储层已回滚，仅提示底层错误
                    _uiState.update { it.copy(deletion = null) }
                    (result.error ?: result.failedAccounts.firstOrNull()?.error)?.let { error ->
                        emitLocalError(error)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(deletion = state.deletion?.copy(deleting = false))
                }
                emitLocalError(e)
            }
        }
    }

    /** 关闭删除确认弹窗 */
    fun dismissDelete() {
        if (_uiState.value.deletion?.deleting == true) return
        _uiState.update { it.copy(deletion = null) }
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

    private fun updateWardrobeSelection() {
        _uiState.update { state ->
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

    private fun WardrobeEntry.toSlot(usage: AccountSkinUsage): WardrobeSlot {
        val usedByLibrary = (usage as? AccountSkinUsage.Library)?.hash == sha256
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
            ownerAccountType = owner.accountType,
            hd = config.hd,
            inUse = inUse
        )
    }

    private fun DefaultSkin.toSlot(usage: AccountSkinUsage): WardrobeSlot {
        val model = AccountSkinStore.defaultSkinModel(this)
        val variant = variantFor(model)
        val inUse = when (usage) {
            is AccountSkinUsage.Default -> usage.skinId == id
            // 微软账号的在线皮肤指向默认皮肤变体时，也按槽位标记使用中
            is AccountSkinUsage.Online -> usage.isDefault && DefaultSkins.findByHash(usage.hash)?.id == id
            else -> false
        }
        return WardrobeSlot(
            id = "default:$id",
            sha256 = variant.sha256,
            model = model,
            group = WardrobeGroup.DEFAULT,
            assetPath = variant.assetPath,
            displayName = id,
            inUse = inUse
        )
    }

    private fun emitToast(text: AndroidStringText, duration: Int = android.widget.Toast.LENGTH_SHORT) {
        eventViewModel.sendToast(text, duration)
    }

    private fun emitError(title: AndroidStringText, message: AndroidStringText) {
        submitError(ErrorViewModel.ThrowableMessage(title, message))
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

    private fun emitLocalError(throwable: Throwable) {
        emitError(
            androidText(R.string.error_import_image),
            androidText(throwable.getMessageOrToString())
        )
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

    fun onCleared() {
        editorJob?.cancel()
        cleanupEditorFile(_uiState.value.editor)
    }
}
