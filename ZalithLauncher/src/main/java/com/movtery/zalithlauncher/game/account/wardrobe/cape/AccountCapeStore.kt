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

package com.movtery.zalithlauncher.game.account.wardrobe.cape

import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.isAuthServerAccount
import com.movtery.zalithlauncher.game.account.isLocalAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.microsoft.MINECRAFT_SERVICES_URL
import com.movtery.zalithlauncher.game.account.wardrobe.shared.WardrobeApplyResult
import com.movtery.zalithlauncher.game.account.wardrobe.shared.WardrobeApplyStatus
import com.movtery.zalithlauncher.game.account.wardrobe.sync.WardrobeSyncCoordinator
import com.movtery.zalithlauncher.game.account.yggdrasil.PlayerProfile
import com.movtery.zalithlauncher.game.account.yggdrasil.changeCape
import com.movtery.zalithlauncher.game.account.yggdrasil.isUsing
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "AccountCapeStore"

object AccountCapeStore {
    private val storage = AccountCapeStorage()
    // 串行化已发布数据的读写与状态刷新
    private val storageLock = Any()
    // 同一账号的应用串行执行，防止并发操作交叉写入绑定
    private val accountMutexes = ConcurrentHashMap<String, Mutex>()

    // 在线快照的内存索引：属主 → 快照。写入 online/ 快照后必须经 invalidateIndexLocked 置空
    private var snapshotIndex: Map<String, OnlineCapeSnapshot>? = null
    // 认证服务器快照的内存索引：属主 → 快照，失效规则同上
    private var authSnapshotIndex: Map<String, OnlineCapeSnapshot>? = null
    // 披风 id → 条目的跨属主去重索引，随快照索引一并失效
    private var entriesById: Map<String, OnlineCapeEntry>? = null

    private val _revision = MutableStateFlow(0L)
    /** 披风状态修订号，在需要刷新披风展示时递增 */
    val revision: StateFlow<Long> = _revision.asStateFlow()

    /** 解析账号当前披风 */
    fun currentCape(account: Account): ResolvedAccountCape? = synchronized(storageLock) {
        when {
            // 离线账号按绑定解析
            account.isLocalAccount() -> when (val binding = storage.readBinding(account.uniqueUUID)) {
                is OfflineCapeBinding.Empty -> null
                is OfflineCapeBinding.Cape -> resolveCapeLocked(binding.id)
            }
            // 微软账号读取自己的 ACTIVE 条目
            account.isMicrosoftAccount() -> {
                val active = snapshotIndexLocked()[account.uniqueUUID]
                    ?.capes?.firstOrNull { it.active }
                active?.let { resolveEntryLocked(it) }
            }
            // 认证服务器账号读取自己的当前披风
            account.isAuthServerAccount() -> {
                val entry = authSnapshotIndexLocked()[account.uniqueUUID]?.capes?.firstOrNull()
                entry?.let { resolveEntryLocked(it) }
            }
            else -> null
        }
    }

    /** @return 账号当前披风的使用标识 */
    fun currentUsage(account: Account): AccountCapeUsage = synchronized(storageLock) {
        when {
            account.isLocalAccount() -> when (val binding = storage.readBinding(account.uniqueUUID)) {
                is OfflineCapeBinding.Empty -> AccountCapeUsage.Empty
                is OfflineCapeBinding.Cape -> {
                    if (resolveCapeLocked(binding.id) != null) {
                        AccountCapeUsage.Cape(binding.id)
                    } else {
                        AccountCapeUsage.Empty
                    }
                }
            }
            account.isMicrosoftAccount() -> {
                val active = snapshotIndexLocked()[account.uniqueUUID]
                    ?.capes?.firstOrNull { it.active }
                if (active != null) AccountCapeUsage.Cape(active.id) else AccountCapeUsage.Empty
            }
            account.isAuthServerAccount() -> {
                val entry = authSnapshotIndexLocked()[account.uniqueUUID]?.capes?.firstOrNull()
                if (entry != null) AccountCapeUsage.Cape(entry.id) else AccountCapeUsage.Empty
            }
            else -> AccountCapeUsage.Empty
        }
    }

    /** @return 披风快照的最近同步时间 */
    fun lastSyncedAt(account: Account): Long = synchronized(storageLock) {
        when {
            account.isMicrosoftAccount() -> snapshotIndexLocked()[account.uniqueUUID]?.lastSyncedAt ?: 0L
            account.isAuthServerAccount() -> authSnapshotIndexLocked()[account.uniqueUUID]?.lastSyncedAt ?: 0L
            else -> 0L
        }
    }

    /** 合并全部微软账号的披风清单，按 id 去重并关联属主后按官方编年序排列。 */
    fun listOnlineCapes(accounts: List<Account>): List<OwnedOnlineCape> = synchronized(storageLock) {
        val snapshots = snapshotIndexLocked()
        val merged = LinkedHashMap<String, OwnedOnlineCape>()
        accounts.filter { it.isMicrosoftAccount() }
            .sortedWith(compareBy<Account> { it.username }.thenBy { it.uniqueUUID })
            .forEach { owner ->
                val snapshot = snapshots[owner.uniqueUUID] ?: return@forEach
                snapshot.capes.forEach { entry ->
                    val textureFile = storage.textureFile(entry.hash)
                    if (!textureFile.isFile) return@forEach
                    val existing = merged[entry.id]
                    merged[entry.id] = existing?.copy(owners = existing.owners + owner)
                        ?: OwnedOnlineCape(
                            id = entry.id,
                            alias = entry.alias,
                            hash = entry.hash,
                            textureFile = textureFile,
                            hd = entry.hd,
                            owners = listOf(owner)
                        )
                }
            }
        sortOnlineCapes(merged.values.toList())
    }

    /** 合并全部认证服务器账号的当前披风，内容寻址去重后按服务器名与用户名排序。 */
    fun listAuthCapes(accounts: List<Account>): List<OwnedAuthCape> = synchronized(storageLock) {
        val snapshots = authSnapshotIndexLocked()
        accounts.filter { it.isAuthServerAccount() }
            .sortedWith(compareBy<Account> { it.username }.thenBy { it.uniqueUUID })
            .mapNotNull { owner ->
                val entry = snapshots[owner.uniqueUUID]?.capes?.firstOrNull() ?: return@mapNotNull null
                val textureFile = storage.textureFile(entry.hash)
                if (!textureFile.isFile) return@mapNotNull null
                OwnedAuthCape(
                    id = entry.id,
                    hash = entry.hash,
                    textureFile = textureFile,
                    hd = entry.hd,
                    owner = owner
                )
            }
    }

    /** 将披风绑定到离线账号 */
    suspend fun applyOffline(account: Account, id: String): WardrobeApplyResult =
        withContext(Dispatchers.IO) {
            require(account.isLocalAccount()) { "Only offline accounts can apply capes" }
            accountMutex(account).withLock {
                synchronized(storageLock) {
                    resolveCapeLocked(id) ?: throw NoSuchElementException("Cape not found: $id")
                    storage.writeBinding(account.uniqueUUID, OfflineCapeBinding.Cape(id))
                    refreshStateLocked()
                }
                WardrobeApplyResult(WardrobeApplyStatus.APPLIED)
            }
        }

    /** 应用披风到微软账号 */
    suspend fun applyMicrosoft(account: Account, id: String): WardrobeApplyResult =
        withContext(Dispatchers.IO) {
            require(account.isMicrosoftAccount()) { "Only Microsoft accounts can switch capes" }
            accountMutex(account).withLock {
                synchronized(storageLock) {
                    val snapshot = storage.readOnlineSnapshot(account.uniqueUUID)
                    snapshot?.capes?.firstOrNull { it.id == id }
                        ?: throw NoSuchElementException("The account does not own the cape: $id")
                }
                WardrobeSyncCoordinator.withMicrosoftAuthorization(account) {
                    changeCape(MINECRAFT_SERVICES_URL, account.accessToken, id)
                }
            }
            pullAfterRemoteChange(account) { snapshot ->
                snapshot.capes.firstOrNull { it.active }?.id == id
            }
        }

    suspend fun applyEmpty(account: Account): WardrobeApplyResult = withContext(Dispatchers.IO) {
        require(account.isLocalAccount() || account.isMicrosoftAccount()) {
            "This account type cannot apply capes"
        }
        if (account.isLocalAccount()) {
            accountMutex(account).withLock {
                synchronized(storageLock) {
                    storage.writeBinding(account.uniqueUUID, OfflineCapeBinding.Empty)
                    refreshStateLocked()
                }
            }
            WardrobeApplyResult(WardrobeApplyStatus.APPLIED)
        } else {
            accountMutex(account).withLock {
                WardrobeSyncCoordinator.withMicrosoftAuthorization(account) {
                    changeCape(MINECRAFT_SERVICES_URL, account.accessToken, "")
                }
            }
            pullAfterRemoteChange(account) { snapshot ->
                snapshot.capes.none { it.active }
            }
        }
    }

    /** 同步协调器下发的披风负载 */
    suspend fun syncFromProfile(
        account: Account,
        capes: List<PlayerProfile.Cape>
    ): AccountCapeSyncResult = withContext(Dispatchers.IO) {
        require(account.isMicrosoftAccount()) { "Only Microsoft accounts provide cape lists" }
        syncCapesLocked(account, capes)
    }

    /** 同步协调器下发的认证服务器当前披风。*/
    suspend fun syncAuthCape(account: Account, capeUrl: String?): AccountCapeSyncResult =
        withContext(Dispatchers.IO) {
            require(account.isAuthServerAccount()) {
                "Only auth-server accounts provide a single active cape"
            }
            accountMutex(account).withLock {
                val entry = capeUrl?.let { url -> buildAuthEntryLocked(account, url) }
                synchronized(storageLock) {
                    storage.writeAuthSnapshot(
                        account.uniqueUUID,
                        OnlineCapeSnapshot(
                            capes = listOfNotNull(entry),
                            lastSyncedAt = System.currentTimeMillis(),
                            urlHashes = entry?.let { mapOf(it.url to it.hash) } ?: emptyMap()
                        )
                    )
                    invalidateIndexLocked()
                    storage.recycleOrphanTextures()
                    refreshStateLocked()
                }
                AccountCapeSyncResult(entryCount = entry?.let { 1 } ?: 0)
            }
        }

    /** 下载或复用认证披风纹理，生成以内容哈希为 id 的条目。 */
    private suspend fun buildAuthEntryLocked(account: Account, url: String): OnlineCapeEntry {
        val knownHash = synchronized(storageLock) {
            authSnapshotIndexLocked()[account.uniqueUUID]?.urlHashes?.get(url)
                ?: snapshotIndexLocked().values.firstNotNullOfOrNull { it.urlHashes[url] }
        }
        val bytes = knownHash?.let { hash ->
            synchronized(storageLock) {
                if (storage.hasTexture(hash)) storage.readTexture(hash) else null
            }
        } ?: downloadRemoteCape(url)
        val validated = validateCapePng(bytes)
        val hash = synchronized(storageLock) { storage.writeTextureIfMissing(bytes) }
        if (knownHash != null && hash != knownHash) {
            throw IOException("Cached cape texture hash mismatch")
        }
        return OnlineCapeEntry(
            id = "auth:$hash",
            alias = "", // 通常没有
            url = url,
            hash = hash,
            active = true,
            hd = validated.width > 64
        )
    }

    /** 清除账号披风绑定与快照 */
    suspend fun removeAccount(account: Account) = withContext(Dispatchers.IO) {
        accountMutex(account).withLock {
            synchronized(storageLock) {
                storage.deleteAccountFiles(account.uniqueUUID)
                invalidateIndexLocked()
                // 属主消失后无任何快照持有的披风，相关离线绑定原子切为 Empty
                orphanCapeIdsLocked().forEach { id ->
                    storage.writeBindingsAtomically(storage.capeBindingsForId(id))
                }
                storage.recycleOrphanTextures()
                refreshStateLocked()
            }
        }
    }

    /** 清理旧版按账号保存的披风缓存目录 */
    suspend fun cleanupLeftovers() = withContext(Dispatchers.IO) {
        @Suppress("DEPRECATION")
        val legacyRoot = PathManager.DIR_ACCOUNT_CAPE
        if (legacyRoot.exists() && !legacyRoot.deleteRecursively()) {
            Logger.warning(TAG, "Unable to clean up the legacy account cape directory")
        }
    }

    private suspend fun pullAfterRemoteChange(
        account: Account,
        expectation: (OnlineCapeSnapshot) -> Boolean
    ): WardrobeApplyResult {
        return try {
            WardrobeSyncCoordinator.syncAccount(account, force = true)
            val upToDate = synchronized(storageLock) {
                storage.readOnlineSnapshot(account.uniqueUUID)?.let(expectation) == true
            }
            if (upToDate) {
                WardrobeApplyResult(WardrobeApplyStatus.APPLIED)
            } else {
                WardrobeApplyResult(
                    WardrobeApplyStatus.REMOTE_APPLIED_LOCAL_SYNC_PENDING,
                    IOException("Remote cape state does not match the snapshot after pull")
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            WardrobeApplyResult(WardrobeApplyStatus.REMOTE_APPLIED_LOCAL_SYNC_PENDING, e)
        }
    }

    private suspend fun syncCapesLocked(
        account: Account,
        remoteCapes: List<PlayerProfile.Cape>
    ): AccountCapeSyncResult {
        val now = System.currentTimeMillis()
        val previousHashes = synchronized(storageLock) {
            snapshotIndexLocked()[account.uniqueUUID]?.urlHashes.orEmpty()
        }
        val urlHashes = previousHashes.toMutableMap()
        val entries = remoteCapes.map { cape ->
            val knownHash = urlHashes[cape.url] ?: synchronized(storageLock) {
                // 全部属主的 URL 反查，内存索引上执行
                snapshotIndexLocked().values.firstNotNullOfOrNull { it.urlHashes[cape.url] }
            }
            val bytes = knownHash?.let { hash ->
                synchronized(storageLock) {
                    if (storage.hasTexture(hash)) storage.readTexture(hash) else null
                }
            } ?: downloadRemoteCape(cape.url)
            val validated = validateCapePng(bytes)
            val hash = synchronized(storageLock) { storage.writeTextureIfMissing(bytes) }
            if (knownHash != null && hash != knownHash) {
                throw IOException("Cached cape texture hash mismatch")
            }
            urlHashes[cape.url] = hash
            OnlineCapeEntry(
                id = cape.id,
                alias = cape.alias,
                url = cape.url,
                hash = hash,
                active = cape.isUsing(),
                hd = validated.width > 64
            )
        }
        synchronized(storageLock) {
            storage.writeOnlineSnapshot(
                account.uniqueUUID,
                OnlineCapeSnapshot(
                    capes = entries,
                    lastSyncedAt = now,
                    urlHashes = urlHashes
                )
            )
            invalidateIndexLocked()
            storage.recycleOrphanTextures()
            refreshStateLocked()
        }
        return AccountCapeSyncResult(entryCount = entries.size)
    }

    private suspend fun downloadRemoteCape(url: String): ByteArray {
        val temp = withContext(Dispatchers.IO) {
            File.createTempFile("account-online-cape-", ".png", PathManager.DIR_CACHE)
        }
        try {
            downloadFile(url = url, outputFile = temp)
            return temp.readBytes()
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    /** @return 无任何在线/认证快照持有、但仍被离线绑定引用的披风 id */
    private fun orphanCapeIdsLocked(): Set<String> {
        val owned = (snapshotIndexLocked().values + authSnapshotIndexLocked().values)
            .flatMap { snapshot -> snapshot.capes.map { it.id } }
            .toSet()
        return storage.readAllBindings().values
            .filterIsInstance<OfflineCapeBinding.Cape>()
            .map { it.id }
            .filter { it !in owned }
            .toSet()
    }

    /**
     * 须持有 storageLock。
     *
     * 属主 → 快照索引，首次访问时构建。
     */
    private fun snapshotIndexLocked(): Map<String, OnlineCapeSnapshot> {
        snapshotIndex?.let { return it }
        val owners = storage.onlineOwnerIds().associateWith { owner ->
            storage.readOnlineSnapshot(owner) ?: OnlineCapeSnapshot()
        }
        snapshotIndex = owners
        return owners
    }

    /** 须持有 storageLock。认证快照索引。 */
    private fun authSnapshotIndexLocked(): Map<String, OnlineCapeSnapshot> {
        authSnapshotIndex?.let { return it }
        val owners = storage.authOwnerIds().associateWith { owner ->
            storage.readAuthSnapshot(owner) ?: OnlineCapeSnapshot()
        }
        authSnapshotIndex = owners
        return owners
    }

    /** 须持有 storageLock。 */
    private fun invalidateIndexLocked() {
        snapshotIndex = null
        authSnapshotIndex = null
        entriesById = null
    }

    /**
     * 须持有 storageLock。
     *
     * 按 id 解析披风；纹理文件缺失时视为不存在。
     */
    private fun resolveCapeLocked(id: String): ResolvedAccountCape? {
        val entry = entriesByIdLocked()[id] ?: return null
        return resolveEntryLocked(entry)
    }

    /** 须持有 storageLock。 */
    private fun resolveEntryLocked(entry: OnlineCapeEntry): ResolvedAccountCape? {
        val file = storage.textureFile(entry.hash)
        if (!file.isFile) return null
        return ResolvedAccountCape(
            id = entry.id,
            alias = entry.alias,
            bytes = file.readBytes(),
            hash = entry.hash
        )
    }

    /**
     * 须持有 storageLock。
     *
     * 披风 id → 条目索引，随快照索引一并构建。
     */
    private fun entriesByIdLocked(): Map<String, OnlineCapeEntry> {
        entriesById?.let { return it }
        val entries = LinkedHashMap<String, OnlineCapeEntry>()
        (snapshotIndexLocked().values + authSnapshotIndexLocked().values).forEach { snapshot ->
            snapshot.capes.forEach { entry -> entries.putIfAbsent(entry.id, entry) }
        }
        entriesById = entries
        return entries
    }

    private fun refreshStateLocked() {
        _revision.update { it + 1 }
        AccountsManager.refreshWardrobe()
    }

    private fun accountMutex(account: Account): Mutex =
        accountMutexes.getOrPut(account.uniqueUUID) { Mutex() }
}
