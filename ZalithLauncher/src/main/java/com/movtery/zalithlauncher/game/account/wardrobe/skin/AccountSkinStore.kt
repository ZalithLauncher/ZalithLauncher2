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

package com.movtery.zalithlauncher.game.account.wardrobe.skin

import com.movtery.zalithlauncher.context.GlobalContext
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.isAuthServerAccount
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.microsoft.MINECRAFT_SERVICES_URL
import com.movtery.zalithlauncher.game.account.wardrobe.shared.WardrobeApplyResult
import com.movtery.zalithlauncher.game.account.wardrobe.shared.WardrobeApplyStatus
import com.movtery.zalithlauncher.game.account.wardrobe.shared.rawPngSha256
import com.movtery.zalithlauncher.game.account.wardrobe.sync.RemoteSkinSnapshot
import com.movtery.zalithlauncher.game.account.wardrobe.sync.WardrobeSyncCoordinator
import com.movtery.zalithlauncher.game.account.wardrobe.sync.WardrobeSyncDomainStatus
import com.movtery.zalithlauncher.game.account.yggdrasil.resetSkin
import com.movtery.zalithlauncher.game.account.yggdrasil.uploadSkin
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.network.downloadFile
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "AccountSkinStore"
/**
 * 管理共享皮肤库、离线账号绑定和在线皮肤快照，协调导入、应用、同步与旧数据迁移。
 */
object AccountSkinStore {
    private val storage = AccountSkinStorage()
    // 串行化已发布数据的读写与状态刷新
    private val storageLock = Any()
    private val migrationMutex = Mutex()
    // 同一账号的应用串行执行，防止并发操作交叉写入绑定与库
    private val accountMutexes = ConcurrentHashMap<String, Mutex>()
    // 默认皮肤臂型覆盖缓存：仅本对象写入，读取须走 defaultModelsLocked
    private var defaultModelsCache: Map<String, WardrobeModel>? = null

    private val _revision = MutableStateFlow(0L)
    /** 衣橱状态修订号，在需要刷新皮肤展示时递增 */
    val revision: StateFlow<Long> = _revision.asStateFlow()

    /**
     * 解析账号当前皮肤，离线账号按绑定解析共享库或在线条目
     * @param allowOwnOnlineFallback 控制 Empty 绑定时是否读取同 UUID 的在线快照
     */
    fun currentSkin(
        account: Account,
        allowOwnOnlineFallback: Boolean = false
    ): ResolvedAccountSkin? = synchronized(storageLock) {
        if (account.isLocalAccount()) {
            // 离线绑定只是索引，实际字节来自共享库、默认皮肤槽位资产或属主 current 指针指向的 generation。
            when (val binding = storage.readBinding(account.uniqueUUID)) {
                is OfflineSkinBinding.Empty -> {
                    if (allowOwnOnlineFallback) resolveOwnOnlineSkinLocked(account) else null
                }
                is OfflineSkinBinding.Library -> resolveLibrarySkinLocked(binding.hash)
                is OfflineSkinBinding.Default -> resolveDefaultSkinLocked(binding.skinId)
                is OfflineSkinBinding.Online -> resolveOnlineSkinLocked(binding.ownerAccountUniqueUUID)
            }
        } else {
            resolveOwnOnlineSkinLocked(account)
        }
    }

    /** 返回账号当前皮肤的使用标识；目标条目缺失时视为未使用。 */
    fun currentUsage(account: Account): AccountSkinUsage = synchronized(storageLock) {
        if (account.isLocalAccount()) {
            when (val binding = storage.readBinding(account.uniqueUUID)) {
                OfflineSkinBinding.Empty -> AccountSkinUsage.Empty
                is OfflineSkinBinding.Library -> {
                    val entry = storage.readLibraryEntry(binding.hash)
                        ?: return@synchronized AccountSkinUsage.Empty
                    AccountSkinUsage.Library(entry.sha256)
                }
                is OfflineSkinBinding.Default -> AccountSkinUsage.Default(binding.skinId)
                is OfflineSkinBinding.Online -> {
                    val entry = storage.readActiveOnlineEntry(binding.ownerAccountUniqueUUID)
                        ?: return@synchronized AccountSkinUsage.Empty
                    AccountSkinUsage.Online(
                        ownerAccountUniqueUUID = binding.ownerAccountUniqueUUID,
                        hash = entry.config.hash,
                        isDefault = false
                    )
                }
            }
        } else {
            val active = storage.readActiveOnlineEntry(account.uniqueUUID)
                ?: return@synchronized AccountSkinUsage.Empty
            AccountSkinUsage.Online(
                ownerAccountUniqueUUID = account.uniqueUUID,
                hash = active.config.hash,
                isDefault = DefaultSkins.findByHash(active.config.hash) != null
            )
        }
    }

    /** 列出用户共享库条目，不包含默认皮肤。 */
    fun listLibrary(): List<WardrobeEntry> = synchronized(storageLock) {
        sortWardrobeLibrary(storage.scanLibrary().filter { it.config.group == WardrobeGroup.LIBRARY })
    }

    /** 默认皮肤的生效臂型：用户覆盖优先，否则为官方默认臂型。 */
    fun defaultSkinModel(skin: DefaultSkin): SkinModelType = synchronized(storageLock) {
        when (defaultModelsLocked()[skin.id]) {
            WardrobeModel.CLASSIC -> SkinModelType.STEVE
            WardrobeModel.SLIM -> SkinModelType.ALEX
            else -> skin.defaultModel
        }
    }

    /** 更新默认皮肤的臂型覆盖并刷新状态；与官方默认臂型一致时移除覆盖。 */
    suspend fun setDefaultSkinModel(id: String, model: SkinModelType) = withContext(Dispatchers.IO) {
        val skin = DefaultSkins.slots.firstOrNull { it.id == id }
            ?: throw NoSuchElementException("Unknown default skin: $id")
        synchronized(storageLock) {
            val models = defaultModelsLocked().toMutableMap()
            if (model == skin.defaultModel) {
                models.remove(id)
            } else {
                models[id] = model.toWardrobeModel()
            }
            storage.writeDefaultSkinModels(models)
            defaultModelsCache = models
            refreshStateLocked()
        }
    }

    /** 列出每个账号唯一的 ACTIVE 在线皮肤，并关联账号信息。 */
    fun listOnlineSkins(accounts: List<Account>): List<OwnedOnlineSkin> = synchronized(storageLock) {
        accounts.mapNotNull { owner ->
            storage.readActiveOnlineEntry(owner.uniqueUUID)?.let { OwnedOnlineSkin(owner, it) }
        }.sortedWith(compareBy<OwnedOnlineSkin> { it.owner.username }.thenBy { it.owner.uniqueUUID })
    }

    /** 校验并导入共享库；默认皮肤首次导入时按默认分组物化，相同哈希直接复用。 */
    suspend fun importSkin(
        png: ByteArray,
        model: SkinModelType? = null
    ): WardrobeImportResult = withContext(Dispatchers.IO) {
        val validated = validateSkinPng(png)
        synchronized(storageLock) {
            importLibraryLocked(png, validated, model).also { refreshStateLocked() }
        }
    }

    /** 从 PNG 文件导入共享库。 */
    suspend fun importSkin(
        file: File,
        model: SkinModelType? = null
    ): WardrobeImportResult = withContext(Dispatchers.IO) {
        importSkin(file.readBytes(), model)
    }

    /** 替换普通库皮肤的内容或模型；内容变化时创建新哈希条目。 */
    suspend fun replaceSkin(
        sha256: String,
        png: ByteArray,
        model: SkinModelType? = null,
        editingAccountId: String? = null
    ): WardrobeEntry = withContext(Dispatchers.IO) {
        val validated = validateSkinPng(png)
        synchronized(storageLock) {
            val oldEntry = storage.readLibraryEntry(sha256)
                ?: throw NoSuchElementException("Library skin not found: $sha256")
            require(oldEntry.config.group == WardrobeGroup.LIBRARY) { "Default skins cannot be replaced" }
            val newHash = rawPngSha256(png)
            val detectedModel = detectSkinModel(validated, model)
            if (newHash == oldEntry.sha256) {
                storage.updateLibraryConfig(
                    oldEntry,
                    oldEntry.config.copy(model = detectedModel.toWardrobeModel(), hd = validated.isHd)
                )
                return@synchronized checkNotNull(storage.readLibraryEntry(newHash)).also {
                    refreshStateLocked()
                }
            }

            storage.readLibraryEntry(newHash)?.let { throw WardrobeHashCollisionException(it) }
            // 内容寻址条目按 COW 替换：新内容写入新哈希，原条目暂不改动。
            val newEntry = storage.createLibraryEntry(
                png,
                oldEntry.config.copy(model = detectedModel.toWardrobeModel(), hd = validated.isHd)
            )
            if (editingAccountId != null) {
                val binding = storage.readBinding(editingAccountId)
                if (binding is OfflineSkinBinding.Library && binding.hash == oldEntry.sha256) {
                    // 只迁移本次编辑账号的绑定，其他账号继续共享旧条目。
                    storage.writeBinding(editingAccountId, OfflineSkinBinding.Library(newHash))
                }
            }
            // 回收无引用旧条目；仍被其他账号引用时保留。
            if (storage.libraryBindings(oldEntry.sha256).isEmpty()) {
                storage.deleteLibraryEntry(oldEntry.sha256)
            }
            refreshStateLocked()
            newEntry
        }
    }

    /** 计算删除库皮肤时需要解除绑定的离线账号。 */
    suspend fun createDeletionPlan(
        sha256: String,
        accounts: List<Account> = AccountsManager.accountsFlow.value
    ): WardrobeDeletionPlan = withContext(Dispatchers.IO) {
        synchronized(storageLock) { deletionPlanLocked(sha256, accounts) }
    }

    /** 解除所有离线绑定后删除普通库条目，失败时恢复原绑定。 */
    suspend fun deleteSkin(
        sha256: String,
        accounts: List<Account> = AccountsManager.accountsFlow.value
    ): WardrobeDeleteResult = withContext(Dispatchers.IO) {
        synchronized(storageLock) {
            val plan = deletionPlanLocked(sha256, accounts)
            val previousBindings = plan.accounts.associate { account ->
                account.uniqueUUID to OfflineSkinBinding.Library(plan.entry.sha256)
            }
            // 先解绑再删文件；删除失败时恢复保存的绑定，避免留下悬空索引。
            try {
                storage.writeBindingsAtomically(
                    previousBindings.mapValues { OfflineSkinBinding.Empty }
                )
                try {
                    storage.deleteLibraryEntry(plan.entry.sha256)
                } catch (e: Exception) {
                    try {
                        storage.writeBindingsAtomically(previousBindings)
                    } catch (rollbackError: Exception) {
                        e.addSuppressed(rollbackError)
                    }
                    throw e
                }
                refreshStateLocked()
                WardrobeDeleteResult(failedAccounts = emptyList(), libraryDeleted = true)
            } catch (e: Exception) {
                val failures = plan.accounts.map { WardrobeAccountFailure(it, e) }
                WardrobeDeleteResult(
                    failedAccounts = failures,
                    libraryDeleted = false,
                    error = e
                )
            }
        }
    }

    /** 将普通库皮肤绑定到离线账号。 */
    suspend fun applyLibrary(account: Account, sha256: String): WardrobeApplyResult =
        withContext(Dispatchers.IO) {
            require(account.isLocalAccount()) { "Only offline accounts can apply shared library skins" }
            accountMutex(account).withLock {
                synchronized(storageLock) {
                    val entry = storage.readLibraryEntry(sha256)
                        ?: throw NoSuchElementException("Library skin not found: $sha256")
                    require(entry.config.group == WardrobeGroup.LIBRARY) {
                        "Default skins must be applied through applyDefault"
                    }
                    storage.writeBinding(account.uniqueUUID, OfflineSkinBinding.Library(entry.sha256))
                    val touchError = runCatching { touchLastUsedLocked(entry) }.exceptionOrNull()
                    refreshStateLocked()
                    WardrobeApplyResult(WardrobeApplyStatus.APPLIED, touchError)
                }
            }
        }

    /**
     * 将全部官方默认皮肤变体物化到共享库
     */
    suspend fun ensureDefaultSkinLibrary() = withContext(Dispatchers.IO) {
        synchronized(storageLock) {
            var created = false
            DefaultSkins.slots.forEach { skin ->
                listOf(skin.wide, skin.slim).forEach { variant ->
                    if (storage.readLibraryEntry(variant.sha256) != null) return@forEach
                    runCatching {
                        val png = GlobalContext.applicationContext.assets
                            .open(variant.assetPath).use { it.readBytes() }
                        val config = WardrobeSkinConfig(
                            model = variant.model.toWardrobeModel(),
                            group = WardrobeGroup.DEFAULT,
                            hd = false
                        )
                        storage.createLibraryEntry(png, config)
                        created = true
                    }.onFailure { e ->
                        Logger.error(TAG, "Failed to materialize default skin ${variant.assetPath}", e)
                    }
                }
            }
            if (created) refreshStateLocked()
        }
    }

    /** 将官方默认皮肤变体应用到离线或 Microsoft 账号。 */
    suspend fun applyDefault(
        account: Account,
        skin: DefaultSkin,
        model: SkinModelType,
        png: ByteArray
    ): WardrobeApplyResult = withContext(Dispatchers.IO) {
        require(account.isLocalAccount() || account.isMicrosoftAccount()) {
            "This account type cannot apply skins"
        }
        val variant = skin.variantFor(model)
        require(rawPngSha256(png) == variant.sha256) { "Default skin bytes do not match ${skin.id}" }
        if (account.isLocalAccount()) {
            // 离线账号只引用槽位，臂型切换时全部跟随
            accountMutex(account).withLock {
                synchronized(storageLock) {
                    storage.writeBinding(account.uniqueUUID, OfflineSkinBinding.Default(skin.id))
                    refreshStateLocked()
                }
                WardrobeApplyResult(WardrobeApplyStatus.APPLIED)
            }
        } else {
            require(account.isMicrosoftAccount()) { "Only Microsoft accounts can upload skins" }
            accountMutex(account).withLock {
                val uploadFile = File.createTempFile("wardrobe-upload-", ".png", PathManager.DIR_CACHE)
                try {
                    uploadFile.writeBytes(png)
                    uploadSkinLocked(account, uploadFile, variant.model)
                } finally {
                    uploadFile.delete()
                }
            }
            pullAfterRemoteChange(account) { it.activeSkinSynchronized && it.entryCount == 1 }
        }
    }

    /** 将来源账号当前的 ACTIVE 在线皮肤绑定到离线账号。 */
    suspend fun applyOnline(
        account: Account,
        ownerAccountUniqueUUID: String
    ): WardrobeApplyResult = withContext(Dispatchers.IO) {
        require(account.isLocalAccount()) { "Only offline accounts can apply online skins" }
        accountMutex(account).withLock {
            synchronized(storageLock) {
                storage.readActiveOnlineEntry(ownerAccountUniqueUUID)
                    ?: throw NoSuchElementException("Active online skin not found: $ownerAccountUniqueUUID")
                storage.writeBinding(
                    account.uniqueUUID,
                    OfflineSkinBinding.Online(ownerAccountUniqueUUID)
                )
                refreshStateLocked()
            }
            WardrobeApplyResult(WardrobeApplyStatus.APPLIED)
        }
    }

    /** 将任意 PNG 与臂型上传为微软账号的远端皮肤，并回拉在线快照 */
    suspend fun applyUpload(
        account: Account,
        png: ByteArray,
        model: SkinModelType
    ): WardrobeApplyResult = withContext(Dispatchers.IO) {
        require(account.isMicrosoftAccount()) { "Only Microsoft accounts can upload skins" }
        val validated = validateSkinPng(png)
        require(!validated.isHd) { "Microsoft accounts cannot apply HD skins" }
        accountMutex(account).withLock {
            val uploadFile = File.createTempFile("wardrobe-upload-", ".png", PathManager.DIR_CACHE)
            try {
                uploadFile.writeBytes(png)
                uploadSkinLocked(account, uploadFile, model)
            } finally {
                uploadFile.delete()
            }
        }
        pullAfterRemoteChange(account) { it.activeSkinSynchronized && it.entryCount == 1 }
    }

    /** 清空离线绑定，或重置 Microsoft 远端皮肤并同步本地快照。 */
    suspend fun applyEmpty(account: Account): WardrobeApplyResult = withContext(Dispatchers.IO) {
        require(account.isLocalAccount() || account.isMicrosoftAccount()) {
            "This account type cannot apply skins"
        }
        if (account.isLocalAccount()) {
            accountMutex(account).withLock {
                synchronized(storageLock) {
                    storage.writeBinding(account.uniqueUUID, OfflineSkinBinding.Empty)
                    refreshStateLocked()
                }
            }
            WardrobeApplyResult(WardrobeApplyStatus.APPLIED)
        } else {
            accountMutex(account).withLock {
                WardrobeSyncCoordinator.withMicrosoftAuthorization(account) {
                    resetSkin(MINECRAFT_SERVICES_URL, account.accessToken)
                }
            }
            // 远端已重置；本地同步失败时保留旧快照并报告待同步状态。
            pullAfterRemoteChange(account) { it.activeSkinSynchronized }
        }
    }

    /** 读取当前快照的同步时间，作为同步节流检查点。 */
    fun onlineLastSyncedAt(accountUniqueUUID: String): Long = synchronized(storageLock) {
        storage.onlineLastSyncedAt(accountUniqueUUID)
    }

    /** 将旧版按账号保存的 PNG 迁移为共享库绑定或在线快照。 */
    suspend fun migrateLegacySkins(accounts: List<Account>): List<WardrobeAccountFailure> =
        withContext(Dispatchers.IO) {
            migrationMutex.withLock {
                val schemaCurrent = synchronized(storageLock) { storage.isSchemaCurrent() }
                if (schemaCurrent) return@withContext emptyList()
                synchronized(storageLock) {
                    // 单 ACTIVE schema 不读取旧的多条目快照，升级时直接清理后重新同步。
                    storage.clearOnlineSnapshots()
                }

                val failures = mutableListOf<WardrobeAccountFailure>()
                // 已有绑定（包括显式 Empty）或在线快照优先，旧文件只填补缺失数据。
                accounts.forEach { account ->
                    try {
                        val legacyFile = storage.legacySkinFile(account.uniqueUUID)
                        if (!legacyFile.isFile) return@forEach
                        val png = legacyFile.readBytes()
                        val validated = validateSkinPng(png)
                        synchronized(storageLock) {
                            if (account.isLocalAccount()) {
                                if (!storage.hasBinding(account.uniqueUUID)) {
                                    val result = importLibraryLocked(png, validated, null)
                                    storage.writeBinding(
                                        account.uniqueUUID,
                                        OfflineSkinBinding.Library(result.entry.sha256)
                                    )
                                }
                            } else if (
                                (account.isMicrosoftAccount() || account.isAuthServerAccount()) &&
                                !storage.hasOnlineSnapshot(account.uniqueUUID)
                            ) {
                                val prepared = storage.prepareOnlineGeneration(
                                    account.uniqueUUID,
                                    lastSyncedAt = 0L,
                                    urlHashes = emptyMap()
                                )
                                try {
                                    // 旧在线 PNG 没有远端元数据，仅保存为未验证的初始快照。
                                    storage.writeOnlineEntry(
                                        prepared,
                                        OnlineSkinConfig(
                                            url = "",
                                            hash = rawPngSha256(png),
                                            model = detectSkinModel(validated, null).toWardrobeModel(),
                                            hd = validated.isHd,
                                            active = true
                                        ),
                                        png
                                    )
                                    storage.commitOnlineGeneration(prepared, emptyMap())
                                } finally {
                                    storage.discardOnlineGeneration(prepared)
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failures += WardrobeAccountFailure(account, e)
                    }
                }

                // 全部成功后才删除旧 DIR 并标记 schema；失败时保留旧数据供下次重试。
                if (failures.isEmpty()) {
                    synchronized(storageLock) {
                        storage.deleteLegacySkins()
                        storage.markSchemaCurrent()
                        refreshStateLocked()
                    }
                }
                failures
            }
        }

    /** 清除账号绑定和在线快照，并解除其他离线账号对其在线皮肤的引用。 */
    suspend fun removeAccount(account: Account) = withContext(Dispatchers.IO) {
        accountMutex(account).withLock {
            synchronized(storageLock) {
                // 先清空指向该属主的远端索引，再删除快照，避免留下悬空绑定。
                storage.writeBindingsAtomically(storage.onlineBindingsForOwner(account.uniqueUUID))
                storage.deleteAccountFiles(account.uniqueUUID)
                refreshStateLocked()
            }
        }
    }

    /** 清理崩溃残留的暂存目录。 */
    suspend fun cleanupLeftovers() = withContext(Dispatchers.IO) {
        storage.cleanupStaging()
    }

    private fun importLibraryLocked(
        png: ByteArray,
        validated: ValidatedSkinPng,
        requestedModel: SkinModelType?
    ): WardrobeImportResult {
        val hash = rawPngSha256(png)
        storage.readLibraryEntry(hash)?.let { entry ->
            return WardrobeImportResult(entry, WardrobeImportType.EXISTING_LIBRARY)
        }
        val config = WardrobeSkinConfig(
            model = detectSkinModel(validated, requestedModel).toWardrobeModel(),
            group = WardrobeGroup.LIBRARY,
            hd = validated.isHd
        )
        val entry = storage.createLibraryEntry(png, config)
        return WardrobeImportResult(entry, WardrobeImportType.IMPORTED)
    }

    private fun resolveLibrarySkinLocked(sha256: String): ResolvedAccountSkin? {
        val entry = storage.readLibraryEntry(sha256) ?: return null
        val skinFile = requireNotNull(entry.skinFile)
        val bytes = skinFile.readBytes()
        if (rawPngSha256(bytes) != entry.sha256) throw IOException("Library skin content hash mismatch")
        return ResolvedAccountSkin(
            bytes = bytes,
            model = entry.config.model.toSkinModelType(),
            hash = entry.sha256
        )
    }

    private fun resolveOwnOnlineSkinLocked(account: Account): ResolvedAccountSkin? {
        val active = storage.readActiveOnlineEntry(account.uniqueUUID) ?: return null
        val bytes = storage.readOnlineBytes(active)
        return ResolvedAccountSkin(
            bytes = bytes,
            model = active.config.model.toSkinModelType(),
            hash = active.config.hash
        )
    }

    private fun resolveOnlineSkinLocked(ownerAccountUniqueUUID: String): ResolvedAccountSkin? {
        val entry = storage.readActiveOnlineEntry(ownerAccountUniqueUUID) ?: return null
        val bytes = storage.readOnlineBytes(entry)
        return ResolvedAccountSkin(
            bytes = bytes,
            model = entry.config.model.toSkinModelType(),
            hash = entry.config.hash
        )
    }

    private suspend fun uploadSkinLocked(
        account: Account,
        uploadFile: File,
        configuredModel: SkinModelType
    ) {
        val model = configuredModel.takeIf { it != SkinModelType.NONE } ?: SkinModelType.STEVE
        WardrobeSyncCoordinator.withMicrosoftAuthorization(account) {
            uploadSkin(MINECRAFT_SERVICES_URL, account.accessToken, uploadFile, model)
        }
    }

    /** 远端变更已提交后，经协调器回拉快照；回拉结果与期望不一致时报待同步状态。 */
    private suspend fun pullAfterRemoteChange(
        account: Account,
        expectation: (AccountSkinSyncResult) -> Boolean
    ): WardrobeApplyResult {
        return try {
            val result = WardrobeSyncCoordinator.syncAccount(account, force = true)
            if (result.skins == WardrobeSyncDomainStatus.SYNCHRONIZED &&
                result.skinsResult?.let(expectation) == true
            ) {
                WardrobeApplyResult(WardrobeApplyStatus.APPLIED)
            } else {
                WardrobeApplyResult(
                    WardrobeApplyStatus.REMOTE_APPLIED_LOCAL_SYNC_PENDING,
                    result.skinsError
                        ?: IOException("Remote skin state does not match the snapshot after pull")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WardrobeApplyResult(WardrobeApplyStatus.REMOTE_APPLIED_LOCAL_SYNC_PENDING, e)
        }
    }

    /** 同步协调器下发的皮肤负载；任何失败都保留上次成功快照。 */
    suspend fun syncFromProfile(
        account: Account,
        remoteSkins: List<RemoteSkinSnapshot>
    ): AccountSkinSyncResult = withContext(Dispatchers.IO) {
        syncFromProfileLocked(account, remoteSkins)
    }

    private suspend fun syncFromProfileLocked(
        account: Account,
        remoteSkins: List<RemoteSkinSnapshot>
    ): AccountSkinSyncResult {
        val hasActiveSkin = remoteSkins.isNotEmpty()
        check(remoteSkins.size <= 1) { "Only one active online skin is allowed" }

        val now = System.currentTimeMillis()
        // 新 generation 在锁外完整下载并校验，current 始终指向上次成功快照。
        val previousUrls = synchronized(storageLock) {
            if (hasActiveSkin) storage.onlineUrlHashes(account.uniqueUUID) else emptyMap()
        }
        val prepared = synchronized(storageLock) {
            storage.prepareOnlineGeneration(account.uniqueUUID, now, previousUrls)
        }
        var committed = false
        try {
            remoteSkins.forEach { remoteSkin ->
                val knownHash = prepared.urlHashes[remoteSkin.url] ?: synchronized(storageLock) {
                    storage.onlineOwnerIds().firstNotNullOfOrNull { owner ->
                        storage.onlineUrlHashes(owner)[remoteSkin.url]
                    }
                }
                val cachedBytes = knownHash?.let { hash ->
                    synchronized(storageLock) {
                        storage.findOnlineBytesByHash(hash, preferredOwner = account.uniqueUUID)
                    }
                }
                val png = cachedBytes ?: downloadRemoteSkin(remoteSkin.url)
                val validated = validateSkinPng(png)
                val hash = rawPngSha256(png)
                if (knownHash != null && hash != knownHash) {
                    throw IOException("Cached online skin hash mismatch")
                }
                val model = remoteSkin.model.takeIf { it != SkinModelType.NONE }
                    ?: detectSkinModel(validated, null)
                storage.writeOnlineEntry(
                    prepared,
                    OnlineSkinConfig(
                        url = remoteSkin.url,
                        hash = hash,
                        model = model.toWardrobeModel(),
                        hd = validated.isHd,
                        active = true
                    ),
                    png
                )
                prepared.urlHashes[remoteSkin.url] = hash
            }

            synchronized(storageLock) {
                // ACTIVE 变化不影响属主绑定；只有权威空响应才解除这些绑定。
                val bindingsToClear = if (hasActiveSkin) {
                    emptyMap()
                } else {
                    storage.onlineBindingsForOwner(account.uniqueUUID)
                }
                // 只有完整 generation 就绪后才切换 current。
                storage.commitOnlineGeneration(prepared, bindingsToClear)
                committed = true
                refreshStateLocked()
            }
            return AccountSkinSyncResult(
                entryCount = remoteSkins.size,
                activeSkinSynchronized = true
            )
        } finally {
            // 任何失败都只清理暂存目录，旧 current 与完整快照保持不变。
            if (!committed) synchronized(storageLock) { storage.discardOnlineGeneration(prepared) }
        }
    }


    private suspend fun downloadRemoteSkin(url: String): ByteArray {
        val temp = withContext(Dispatchers.IO) {
            File.createTempFile("account-online-skin-", ".png", PathManager.DIR_CACHE)
        }
        try {
            downloadFile(url = url, outputFile = temp)
            return temp.readBytes().also { validateSkinPng(it) }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun deletionPlanLocked(sha256: String, accounts: List<Account>): WardrobeDeletionPlan {
        val entry = storage.readLibraryEntry(sha256)
            ?: throw NoSuchElementException("Library skin not found: $sha256")
        require(entry.config.group == WardrobeGroup.LIBRARY) { "Default skins cannot be deleted" }
        val boundAccountIds = storage.libraryBindings(sha256).keys
        return WardrobeDeletionPlan(
            entry,
            accounts.filter { it.isLocalAccount() && it.uniqueUUID in boundAccountIds }
        )
    }

    private fun touchLastUsedLocked(entry: WardrobeEntry) {
        storage.updateLibraryConfig(entry, entry.config.copy(lastUsedAt = System.currentTimeMillis()))
    }

    /**
     * 须持有 storageLock。
     *
     * 默认皮肤臂型覆盖缓存，首次访问时构建。
     */
    private fun defaultModelsLocked(): Map<String, WardrobeModel> {
        defaultModelsCache?.let { return it }
        val models = storage.readDefaultSkinModels()
        defaultModelsCache = models
        return models
    }

    private fun detectSkinModel(
        validated: ValidatedSkinPng,
        requestedModel: SkinModelType?
    ): SkinModelType = when (validated.type) {
        SkinType.Classic -> SkinModelType.STEVE
        SkinType.DualLayer -> requestedModel?.takeIf { it != SkinModelType.NONE }
            ?: if (validated.isSlim) SkinModelType.ALEX else SkinModelType.STEVE
        SkinType.Invalid -> throw InvalidSkinException("Invalid skin")
    }

    /** 通过修订号通知皮肤相关界面刷新 */
    private fun refreshStateLocked() {
        _revision.value++
        AccountsManager.refreshWardrobe()
    }

    private fun accountMutex(account: Account): Mutex =
        accountMutexes.getOrPut(account.uniqueUUID) { Mutex() }

    /** 须持有 storageLock。按官方角色 ID 解析默认皮肤槽位的当前变体；变体条目由启动初始化保证。 */
    private fun resolveDefaultSkinLocked(skinId: String): ResolvedAccountSkin? {
        val skin = DefaultSkins.slots.firstOrNull { it.id == skinId } ?: return null
        val variant = skin.variantFor(defaultSkinModel(skin))
        return runCatching { resolveLibrarySkinLocked(variant.sha256) }.getOrNull()
    }
}