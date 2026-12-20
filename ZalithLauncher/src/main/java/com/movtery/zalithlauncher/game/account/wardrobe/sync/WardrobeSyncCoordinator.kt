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

package com.movtery.zalithlauncher.game.account.wardrobe.sync

import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.isAuthServerAccount
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.microsoft.MINECRAFT_SERVICES_URL
import com.movtery.zalithlauncher.game.account.refreshMicrosoft
import com.movtery.zalithlauncher.game.account.wardrobe.cape.AccountCapeStore
import com.movtery.zalithlauncher.game.account.wardrobe.cape.AccountCapeSyncResult
import com.movtery.zalithlauncher.game.account.wardrobe.skin.AccountSkinStore
import com.movtery.zalithlauncher.game.account.wardrobe.skin.AccountSkinSyncResult
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinFileDownloader
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinModelType
import com.movtery.zalithlauncher.game.account.yggdrasil.PlayerProfile
import com.movtery.zalithlauncher.game.account.yggdrasil.executeWithAuthorization
import com.movtery.zalithlauncher.game.account.yggdrasil.findUsing
import com.movtery.zalithlauncher.game.account.yggdrasil.getPlayerProfile
import com.movtery.zalithlauncher.game.account.yggdrasil.getSkinModel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "WardrobeSyncCoordinator"
private val SYNC_INTERVAL_MS = TimeUnit.DAYS.toMillis(1)
/** 域同步失败后的短暂退避窗口，期间不再重试该域 */
private val FAILURE_RETRY_MS = TimeUnit.MINUTES.toMillis(5)

/** 单个域在一次同步中的状态。 */
enum class WardrobeSyncDomainStatus {
    /** 已同步 */
    SYNCHRONIZED,
    /** 节流窗口内跳过，或不适用于该账号类型 */
    SKIPPED,
    /** 同步失败，保留上次成功数据 */
    FAILED
}

/** 一次账号在线同步的聚合结果，域间失败互不影响。 */
data class WardrobeSyncResult(
    val skins: WardrobeSyncDomainStatus,
    val capes: WardrobeSyncDomainStatus,
    val skinsResult: AccountSkinSyncResult? = null,
    val capesResult: AccountCapeSyncResult? = null,
    val skinsError: Throwable? = null,
    val capesError: Throwable? = null
)

/**
 * 远端负载
 * 微软经 profile API 提供皮肤与披风清单
 * 外置认证提供 ACTIVE 皮肤与当前披风
 */
internal data class RemoteProfileFetch(
    val skins: List<RemoteSkinSnapshot>,
    val capes: List<PlayerProfile.Cape> = emptyList(),
    /** 认证服务器当前披风的纹理地址；远端无披风时为 null */
    val authCapeUrl: String? = null
)

/**
 * 衣橱在线同步的唯一入口，统一拉取远端负载并分发到 [AccountSkinStore]、[AccountCapeStore]，
 * 统一节流与并发规则，各域失败域相互独立。
 */
object WardrobeSyncCoordinator {
    // 同一账号的同步串行执行，防止并发操作交叉提交快照
    private val accountMutexes = ConcurrentHashMap<String, Mutex>()

    // 各账号两域的最近失败时间戳，用于失败后的短退避
    private val failureBackoff = ConcurrentHashMap<String, DomainFailures>()

    /** 单账号两域的最近失败时间戳；0 表示上次同步成功或尚未失败 */
    private data class DomainFailures(
        val skinsAt: Long = 0L,
        val capesAt: Long = 0L
    )

    /** 统一同步账号的皮肤与披风 */
    suspend fun syncAccount(account: Account, force: Boolean = false): WardrobeSyncResult {
        require(account.isMicrosoftAccount() || account.isAuthServerAccount()) {
            "Online account required"
        }
        // 锁外检查避免无效排队，账号锁内复查防止等待期间重复同步。
        if (!force && isBlocked(account)) {
            return skippedResult()
        }
        return accountMutex(account).withLock {
            if (!force && isBlocked(account)) {
                return@withLock skippedResult()
            }
            // 两域节流分开判断，仅同步到期的域
            val skinsDue = force || !isSkinsBlocked(account)
            val capesDue = force || !isCapesBlocked(account)
            if (!skinsDue && !capesDue) {
                return@withLock skippedResult()
            }
            // 统一拉取账号的档案配置
            val profile = fetchRemoteProfile(account)
            val skinsOutcome: SyncDomainOutcome<AccountSkinSyncResult> =
                if (skinsDue) {
                    runSyncDomain { AccountSkinStore.syncFromProfile(account, profile.skins) }
                } else {
                    SyncDomainOutcome(WardrobeSyncDomainStatus.SKIPPED)
                }
            val capesOutcome: SyncDomainOutcome<AccountCapeSyncResult> = when {
                !capesDue -> SyncDomainOutcome(WardrobeSyncDomainStatus.SKIPPED)
                account.isMicrosoftAccount() -> runSyncDomain {
                    AccountCapeStore.syncFromProfile(account, profile.capes)
                }
                account.isAuthServerAccount() -> runSyncDomain {
                    AccountCapeStore.syncAuthCape(account, profile.authCapeUrl)
                }
                else -> SyncDomainOutcome(WardrobeSyncDomainStatus.SYNCHRONIZED, null, null)
            }
            recordFailures(account, skinsOutcome.status, capesOutcome.status)
            WardrobeSyncResult(
                skins = skinsOutcome.status,
                capes = capesOutcome.status,
                skinsResult = skinsOutcome.result,
                capesResult = capesOutcome.result,
                skinsError = skinsOutcome.error,
                capesError = capesOutcome.error
            )
        }
    }

    internal data class SyncDomainOutcome<T>(
        val status: WardrobeSyncDomainStatus,
        val result: T? = null,
        val error: Throwable? = null
    )

    internal inline fun <T> runSyncDomain(block: () -> T): SyncDomainOutcome<T> {
        return try {
            SyncDomainOutcome(WardrobeSyncDomainStatus.SYNCHRONIZED, block(), null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncDomainOutcome(WardrobeSyncDomainStatus.FAILED, null, e)
        }
    }

    /** 两域均处于节流或失败退避时，无需排队同步 */
    private fun isBlocked(account: Account): Boolean =
        isSkinsBlocked(account) && isCapesBlocked(account)

    /** 皮肤快照的同步时间即皮肤域节流检查点；失败同步不会延长节流窗口 */
    private fun isSkinsBlocked(account: Account): Boolean =
        isIntervalThrottled(AccountSkinStore.onlineLastSyncedAt(account.uniqueUUID)) ||
            isFailureBackedOff(account) { it.skinsAt }

    /** 披风快照的同步时间即披风域节流检查点 */
    private fun isCapesBlocked(account: Account): Boolean =
        isIntervalThrottled(AccountCapeStore.lastSyncedAt(account)) ||
            isFailureBackedOff(account) { it.capesAt }

    /** 检查点为 0 表示尚无成功快照，不节流 */
    private fun isIntervalThrottled(checkpoint: Long): Boolean =
        checkpoint != 0L && System.currentTimeMillis() - checkpoint < SYNC_INTERVAL_MS

    private fun isFailureBackedOff(account: Account, failedAt: (DomainFailures) -> Long): Boolean {
        val failures = failureBackoff[account.uniqueUUID] ?: return false
        val at = failedAt(failures)
        return at != 0L && System.currentTimeMillis() - at < FAILURE_RETRY_MS
    }

    /** 失败的域进入短退避；成功的域清除退避 */
    private fun recordFailures(
        account: Account,
        skins: WardrobeSyncDomainStatus,
        capes: WardrobeSyncDomainStatus
    ) {
        val now = System.currentTimeMillis()
        failureBackoff.compute(account.uniqueUUID) { _, _ ->
            val failures = DomainFailures(
                skinsAt = if (skins == WardrobeSyncDomainStatus.FAILED) now else 0L,
                capesAt = if (capes == WardrobeSyncDomainStatus.FAILED) now else 0L
            )
            if (failures.skinsAt == 0L && failures.capesAt == 0L) null else failures
        }
    }

    private fun skippedResult(): WardrobeSyncResult = WardrobeSyncResult(
        skins = WardrobeSyncDomainStatus.SKIPPED,
        capes = WardrobeSyncDomainStatus.SKIPPED
    )

    private fun accountMutex(account: Account): Mutex =
        accountMutexes.getOrPut(account.uniqueUUID) { Mutex() }

    internal suspend fun <T> withMicrosoftAuthorization(
        account: Account,
        block: suspend () -> T
    ): T = executeWithAuthorization(
        block = block,
        onRefreshRequest = {
            account.refreshMicrosoft()
            AccountsManager.suspendSaveAccountWithoutSwitching(account)
        }
    )

    private suspend fun fetchRemoteProfile(account: Account): RemoteProfileFetch {
        if (account.isMicrosoftAccount()) {
            val profile = withMicrosoftAuthorization(account) {
                getPlayerProfile(MINECRAFT_SERVICES_URL, account.accessToken)
            }
            return RemoteProfileFetch(
                skins = listOfNotNull(profile.skins.findUsing()?.let { skin ->
                    RemoteSkinSnapshot(
                        url = skin.url,
                        model = skin.getSkinModel()
                    )
                }),
                capes = profile.capes
            )
        }
        // 认证服务器账号使用通用的 Yggdrasil 拉取
        val baseUrl = requireNotNull(account.otherBaseUrl).removeSuffix("/") + "/sessionserver/"
        val profile = SkinFileDownloader().fetchOrNull(baseUrl, account.profileId)
        return RemoteProfileFetch(
            skins = listOfNotNull(profile?.skin?.let { skin ->
                RemoteSkinSnapshot(
                    url = skin.url,
                    model = skin.modelType
                )
            }),
            authCapeUrl = profile?.capeUrl
        )
    }
}

/** 远端 ACTIVE 皮肤的元数据快照 */
data class RemoteSkinSnapshot(
    val url: String,
    val model: SkinModelType
)
