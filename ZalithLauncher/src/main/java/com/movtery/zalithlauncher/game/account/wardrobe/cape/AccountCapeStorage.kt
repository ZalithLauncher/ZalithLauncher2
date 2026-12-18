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

import com.movtery.zalithlauncher.game.account.wardrobe.shared.atomicReplaceFile
import com.movtery.zalithlauncher.game.account.wardrobe.shared.normalizedSha256
import com.movtery.zalithlauncher.game.account.wardrobe.shared.rawPngSha256
import com.movtery.zalithlauncher.game.account.wardrobe.shared.restoreWardrobeFile
import com.movtery.zalithlauncher.game.account.wardrobe.shared.safeStorageComponent
import com.movtery.zalithlauncher.game.account.wardrobe.shared.wardrobeJson
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.io.IOException
import kotlinx.serialization.SerializationStrategy

private const val TAG = "AccountCapeStorage"

internal class AccountCapeStorage(
    private val rootProvider: () -> File = { File(PathManager.DIR_ACCOUNT_WARDROBE, "capes") }
) {
    private val json = wardrobeJson

    val root: File
        get() = rootProvider()

    val texturesRoot: File
        get() = File(root, "textures")

    val onlineRoot: File
        get() = File(root, "online")

    val authRoot: File
        get() = File(root, "auth")

    val bindingsRoot: File
        get() = File(root, "bindings")

    /** 内容寻址纹理文件。 */
    fun textureFile(sha256: String): File = File(texturesRoot, "${normalizedSha256(sha256)}.png")

    fun hasTexture(sha256: String): Boolean = textureFile(sha256).isFile

    /**
     * 已存在的相同内容直接复用
     * @return 内容 hash
     */
    fun writeTextureIfMissing(bytes: ByteArray): String {
        val hash = rawPngSha256(bytes)
        if (!hasTexture(hash)) {
            atomicReplaceFile(textureFile(hash), bytes)
        }
        return hash
    }

    /** 读取纹理字节 */
    fun readTexture(sha256: String): ByteArray {
        val hash = normalizedSha256(sha256)
        val file = textureFile(hash)
        if (!file.isFile) throw IOException("Missing cape texture: $hash")
        return file.readBytes()
    }

    /** 读取并验证账号披风快照；损坏时移除文件并返回 null */
    fun readOnlineSnapshot(ownerAccountUniqueUUID: String): OnlineCapeSnapshot? {
        val file = onlineSnapshotFile(ownerAccountUniqueUUID)
        if (!file.isFile) return null
        return try {
            json.decodeFromString(OnlineCapeSnapshot.serializer(), file.readText())
        } catch (e: Exception) {
            Logger.warning(TAG, "Removing a corrupted online cape snapshot: ${file.name}", e)
            file.delete()
            null
        }
    }

    fun writeOnlineSnapshot(ownerAccountUniqueUUID: String, snapshot: OnlineCapeSnapshot) {
        snapshot.capes.forEach { entry ->
            if (!hasTexture(entry.hash)) {
                throw IOException("Cape texture is missing before snapshot publish: ${entry.hash}")
            }
        }
        atomicReplaceFile(
            onlineSnapshotFile(ownerAccountUniqueUUID),
            encode(OnlineCapeSnapshot.serializer(), snapshot)
        )
    }

    /** 列出具有披风快照的属主 ID */
    fun onlineOwnerIds(): List<String> = onlineRoot.listFiles()
        ?.filter { it.isFile && it.name.endsWith(".json") && !it.name.startsWith('.') }
        ?.map { it.name.removeSuffix(".json") }
        .orEmpty()

    /** 读取认证服务器账号的披风快照；损坏时移除文件并返回 null */
    fun readAuthSnapshot(ownerAccountUniqueUUID: String): OnlineCapeSnapshot? {
        val file = authSnapshotFile(ownerAccountUniqueUUID)
        if (!file.isFile) return null
        return try {
            json.decodeFromString(OnlineCapeSnapshot.serializer(), file.readText())
        } catch (e: Exception) {
            Logger.warning(TAG, "Removing a corrupted auth cape snapshot: ${file.name}", e)
            file.delete()
            null
        }
    }

    fun writeAuthSnapshot(ownerAccountUniqueUUID: String, snapshot: OnlineCapeSnapshot) {
        snapshot.capes.forEach { entry ->
            if (!hasTexture(entry.hash)) {
                throw IOException("Cape texture is missing before snapshot publish: ${entry.hash}")
            }
        }
        atomicReplaceFile(
            authSnapshotFile(ownerAccountUniqueUUID),
            encode(OnlineCapeSnapshot.serializer(), snapshot)
        )
    }

    /** 列出具有认证披风快照的属主 ID */
    fun authOwnerIds(): List<String> = authRoot.listFiles()
        ?.filter { it.isFile && it.name.endsWith(".json") && !it.name.startsWith('.') }
        ?.map { it.name.removeSuffix(".json") }
        .orEmpty()

    /** 是否存在披风绑定文件 */
    fun hasBinding(accountUniqueUUID: String): Boolean = bindingFile(accountUniqueUUID).isFile

    /** 读取并验证离线披风索引；损坏时移除文件并降级为 Empty。 */
    fun readBinding(accountUniqueUUID: String): OfflineCapeBinding {
        val file = bindingFile(accountUniqueUUID)
        if (!file.isFile) return OfflineCapeBinding.Empty
        return try {
            json.decodeFromString(OfflineCapeBinding.serializer(), file.readText())
        } catch (e: Exception) {
            Logger.warning(TAG, "Removing a corrupted cape binding: ${file.name}", e)
            file.delete()
            OfflineCapeBinding.Empty
        }
    }

    /** 替换单个账号的披风绑定文件。 */
    fun writeBinding(accountUniqueUUID: String, binding: OfflineCapeBinding) {
        writeBindingsAtomically(mapOf(accountUniqueUUID to binding))
    }

    /** 批量替换绑定；任一写入失败时恢复本次已修改的文件。 */
    fun writeBindingsAtomically(bindings: Map<String, OfflineCapeBinding>) {
        if (bindings.isEmpty()) return
        // 保存原始字节，部分写入失败时按原样回滚，而不是重编码旧绑定。
        val previous = bindings.keys.associateWith { accountId ->
            val file = bindingFile(accountId)
            if (file.isFile) file.readBytes() else null
        }
        val written = mutableListOf<String>()
        try {
            bindings.forEach { (accountId, binding) ->
                atomicReplaceFile(
                    bindingFile(accountId),
                    encode(OfflineCapeBinding.serializer(), binding)
                )
                written += accountId
            }
        } catch (e: Exception) {
            written.forEach { accountId ->
                restoreWardrobeFile(bindingFile(accountId), previous.getValue(accountId), e)
            }
            throw e
        }
    }

    /** 返回引用指定披风 id 的全部绑定 */
    fun capeBindingsForId(capeId: String): Map<String, OfflineCapeBinding> =
        readAllBindings().mapNotNull { (accountId, binding) ->
            if (binding is OfflineCapeBinding.Cape && binding.id == capeId) {
                accountId to OfflineCapeBinding.Empty
            } else {
                null
            }
        }.toMap()

    /** 读取全部披风绑定。 */
    fun readAllBindings(): Map<String, OfflineCapeBinding> = bindingsRoot.listFiles()
        ?.filter { it.isFile && it.name.endsWith(".json") && !it.name.startsWith('.') }
        .orEmpty()
        .associate { file ->
            file.name.removeSuffix(".json") to readBinding(file.name.removeSuffix(".json"))
        }

    /** 删除账号自身绑定及其在线与认证披风快照。 */
    fun deleteAccountFiles(accountUniqueUUID: String) {
        val binding = bindingFile(accountUniqueUUID)
        if (binding.exists() && !binding.delete()) throw IOException("Unable to delete cape binding")
        val onlineSnapshot = onlineSnapshotFile(accountUniqueUUID)
        if (onlineSnapshot.exists() && !onlineSnapshot.delete()) throw IOException("Unable to delete online cape snapshot")
        val authSnapshot = authSnapshotFile(accountUniqueUUID)
        if (authSnapshot.exists() && !authSnapshot.delete()) throw IOException("Unable to delete auth cape snapshot")
    }

    /** 回收未被任何在线/认证快照引用的纹理。 */
    fun recycleOrphanTextures() {
        val referenced = (onlineOwnerIds() + authOwnerIds())
            .flatMap { owner ->
                (readOnlineSnapshot(owner) ?: readAuthSnapshot(owner))?.capes?.map { it.hash }.orEmpty()
            }
            .toSet()
        texturesRoot.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".png") }
            ?.forEach { file ->
                if (file.name.removeSuffix(".png") !in referenced && !file.delete()) {
                    Logger.warning(TAG, "Unable to recycle cape texture: ${file.name}")
                }
            }
    }

    private fun onlineSnapshotFile(ownerAccountUniqueUUID: String): File =
        File(onlineRoot, "${safeStorageComponent(ownerAccountUniqueUUID)}.json")

    private fun authSnapshotFile(ownerAccountUniqueUUID: String): File =
        File(authRoot, "${safeStorageComponent(ownerAccountUniqueUUID)}.json")

    private fun bindingFile(accountUniqueUUID: String): File =
        File(bindingsRoot, "${safeStorageComponent(accountUniqueUUID)}.json")


    private fun <T> encode(serializer: SerializationStrategy<T>, value: T): ByteArray =
        json.encodeToString(serializer, value).toByteArray(Charsets.UTF_8)
}
