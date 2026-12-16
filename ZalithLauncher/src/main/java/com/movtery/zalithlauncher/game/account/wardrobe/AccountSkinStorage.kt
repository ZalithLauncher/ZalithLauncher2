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

package com.movtery.zalithlauncher.game.account.wardrobe

import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json

private const val SKIN_FILE_NAME = "skin.png"
private const val CONFIG_FILE_NAME = "config.json"
private const val SCHEMA_FILE_NAME = "schema.json"
private const val CURRENT_SCHEMA_VERSION = 2
private const val CURRENT_POINTER_NAME = "current.json"
private const val GENERATION_METADATA_NAME = "generation.json"
private const val ACTIVE_ENTRY_DIRECTORY = "active"
private const val TAG = "AccountSkinStorage"
private val SHA256_PATTERN = Regex("[0-9a-f]{64}")
private val SAFE_COMPONENT_PATTERN = Regex("[0-9A-Za-z][0-9A-Za-z._-]{0,127}")

/** schema.json 中记录的旧数据迁移版本。 */
@Serializable
private data class SchemaMarker(
    @SerialName("version")
    val version: Int
)

/** current.json 的内容，标识唯一对读取方可见的在线 generation。 */
@Serializable
private data class OnlineCurrentPointer(
    @SerialName("generation")
    val generation: String
)

/** 随完整在线 generation 一起提交的元数据。 */
@Serializable
private data class OnlineGenerationMetadata(
    /** 当前快照记录的同步时间戳，用于同步节流 */
    @SerialName("lastSyncedAt")
    val lastSyncedAt: Long,
    /** URL 到内容哈希的缓存索引，供后续同步复用已下载内容 */
    @SerialName("urlHashes")
    val urlHashes: Map<String, String> = emptyMap()
)

/** 在线同步的私有暂存 generation，提交前不对读取方可见。 */
internal data class PreparedOnlineGeneration(
    val ownerAccountUniqueUUID: String,
    val generation: String,
    val directory: File,
    val lastSyncedAt: Long,
    val urlHashes: MutableMap<String, String>
)

internal class AccountSkinStorage(
    private val rootProvider: () -> File = { PathManager.DIR_ACCOUNT_WARDROBE },
    private val legacyRootProvider: () -> File = { PathManager.DIR_ACCOUNT_SKIN }
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    val root: File
        get() = rootProvider()

    val libraryRoot: File
        get() = File(root, "library")

    val bindingsRoot: File
        get() = File(root, "bindings")

    val onlineRoot: File
        get() = File(root, "online")

    /** @return 旧版账号皮肤目录中的 PNG 文件 */
    fun legacySkinFile(accountUniqueUUID: String): File =
        File(legacyRootProvider(), "${safeComponent(accountUniqueUUID)}.png")

    /** 检查旧数据迁移是否完成，并拒绝高于当前版本的 schema。 */
    fun isSchemaCurrent(): Boolean {
        val file = File(root, SCHEMA_FILE_NAME)
        if (!file.isFile) return false
        val marker = json.decodeFromString(SchemaMarker.serializer(), file.readText())
        check(marker.version <= CURRENT_SCHEMA_VERSION) { "Unsupported account skin schema: ${marker.version}" }
        return marker.version == CURRENT_SCHEMA_VERSION
    }

    /** 使用临时文件写入当前 schema 标记。 */
    fun markSchemaCurrent() {
        ensureDirectory(root)
        atomicReplaceFile(
            File(root, SCHEMA_FILE_NAME),
            encode(SchemaMarker.serializer(), SchemaMarker(CURRENT_SCHEMA_VERSION))
        )
    }

    /** 删除旧版账号皮肤目录。 */
    fun deleteLegacySkins() {
        val legacyRoot = legacyRootProvider()
        if (legacyRoot.exists() && !legacyRoot.deleteRecursively()) {
            throw IOException("Unable to clear legacy account skins")
        }
    }

    /** 清除不兼容 schema 留下的全部在线快照。 */
    fun clearOnlineSnapshots() {
        if (onlineRoot.exists() && !onlineRoot.deleteRecursively()) {
            throw IOException("Unable to clear legacy online skin snapshots")
        }
    }

    /** 扫描库目录；损坏条目记录日志并跳过，不中断整体扫描。 */
    fun scanLibrary(): List<WardrobeEntry> {
        val entries = mutableListOf<WardrobeEntry>()
        val directories = libraryRoot.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith('.') }
            .orEmpty()
        directories.forEach { directory ->
            try {
                entries += checkNotNull(readLibraryEntry(directory.name))
            } catch (e: Exception) {
                Logger.warning(TAG, "Skipped a corrupted wardrobe entry: ${directory.name}", e)
            }
        }
        return entries
    }

    /** 读取并校验一个按内容哈希寻址的库条目。 */
    fun readLibraryEntry(sha256: String): WardrobeEntry? {
        val normalized = sha256.lowercase(Locale.ROOT)
        val directory = File(libraryRoot, normalized)
        if (!directory.isDirectory) return null
        require(SHA256_PATTERN.matches(normalized)) { "Invalid library skin hash" }

        val skinFile = File(directory, SKIN_FILE_NAME)
        val configFile = File(directory, CONFIG_FILE_NAME)
        if (!skinFile.isFile) throw IOException("Missing library skin.png")
        if (!configFile.isFile) throw IOException("Missing library config.json")

        val config = json.decodeFromString(WardrobeSkinConfig.serializer(), configFile.readText())
        val actualHash = rawPngSha256(skinFile.readBytes())
        if (actualHash != normalized) throw IOException("Library skin hash does not match its directory")
        return WardrobeEntry(
            sha256 = normalized,
            config = config,
            skinFile = skinFile,
            configFile = configFile,
            addedAt = skinFile.lastModified(),
            defaultSkinId = DefaultSkins.findByHash(normalized)?.id
        )
    }

    /** 暂存完整的库条目后移动到哈希目录，避免发布半写入文件。 */
    fun createLibraryEntry(png: ByteArray, config: WardrobeSkinConfig): WardrobeEntry {
        val hash = rawPngSha256(png)
        readLibraryEntry(hash)?.let { return it }
        ensureDirectory(libraryRoot)
        val staging = Files.createTempDirectory(libraryRoot.toPath(), ".import-").toFile()
        try {
            writeNewFile(File(staging, SKIN_FILE_NAME), png)
            writeNewFile(File(staging, CONFIG_FILE_NAME), encode(WardrobeSkinConfig.serializer(), config))
            // 同文件系统内直接发布整个目录，读取方不会看到缺少配置的条目。
            move(staging, File(libraryRoot, hash), replaceExisting = false)
            return checkNotNull(readLibraryEntry(hash))
        } finally {
            if (staging.exists()) staging.deleteRecursively()
        }
    }

    /** 使用临时文件替换库条目的配置，不改变其内容哈希。 */
    fun updateLibraryConfig(entry: WardrobeEntry, config: WardrobeSkinConfig) {
        val configFile = entry.configFile ?: throw IOException("Library skin has no config file")
        atomicReplaceFile(configFile, encode(WardrobeSkinConfig.serializer(), config))
    }

    /** 删除指定哈希的库条目及其全部文件。 */
    fun deleteLibraryEntry(sha256: String) {
        val directory = File(libraryRoot, normalizedHash(sha256))
        if (directory.exists() && !directory.deleteRecursively()) {
            throw IOException("Unable to delete library skin")
        }
    }

    /** 是否存在绑定文件；显式 Empty 也视为已有记录。 */
    fun hasBinding(accountUniqueUUID: String): Boolean = bindingFile(accountUniqueUUID).isFile

    /** 读取并验证离线皮肤索引 */
    fun readBinding(accountUniqueUUID: String): OfflineSkinBinding {
        val file = bindingFile(accountUniqueUUID)
        // 没有绑定文件时返回 Empty
        if (!file.isFile) return OfflineSkinBinding.Empty
        return json.decodeFromString(OfflineSkinBinding.serializer(), file.readText()).also { binding ->
            when (binding) {
                is OfflineSkinBinding.Empty -> Unit
                // 验证离线皮肤索引
                is OfflineSkinBinding.Library -> normalizedHash(binding.hash)
                is OfflineSkinBinding.Online -> safeComponent(binding.ownerAccountUniqueUUID)
            }
        }
    }

    /** 替换单个账号的绑定文件。 */
    fun writeBinding(accountUniqueUUID: String, binding: OfflineSkinBinding) {
        writeBindingsAtomically(mapOf(accountUniqueUUID to binding))
    }

    /** 批量替换绑定；任一写入失败时恢复本次已修改的文件。 */
    fun writeBindingsAtomically(bindings: Map<String, OfflineSkinBinding>) {
        if (bindings.isEmpty()) return
        // 保存原始字节，部分写入失败时按原样回滚，而不是重编码旧绑定。
        val previous = bindings.keys.associateWith { accountId ->
            val file = bindingFile(accountId)
            if (file.isFile) file.readBytes() else null
        }
        val written = mutableListOf<String>()
        try {
            bindings.forEach { (accountId, binding) ->
                val file = bindingFile(accountId)
                atomicReplaceFile(file, encode(OfflineSkinBinding.serializer(), binding))
                written += accountId
            }
        } catch (e: Exception) {
            written.forEach { accountId ->
                try {
                    restoreFile(bindingFile(accountId), previous.getValue(accountId))
                } catch (rollbackError: Exception) {
                    e.addSuppressed(rollbackError)
                }
            }
            throw e
        }
    }

    /** 找出引用指定库哈希的全部账号绑定。 */
    fun libraryBindings(sha256: String): Map<String, OfflineSkinBinding.Library> {
        val hash = normalizedHash(sha256)
        return readAllBindings().mapNotNull { (accountId, binding) ->
            if (binding is OfflineSkinBinding.Library && binding.hash.equals(hash, ignoreCase = true)) {
                accountId to OfflineSkinBinding.Library(hash)
            } else {
                null
            }
        }.toMap()
    }

    /** 返回引用指定在线属主的全部绑定，重置值均为 Empty。 */
    fun onlineBindingsForOwner(ownerAccountUniqueUUID: String): Map<String, OfflineSkinBinding> =
        readAllBindings().mapNotNull { (accountId, binding) ->
            if (binding is OfflineSkinBinding.Online &&
                binding.ownerAccountUniqueUUID == ownerAccountUniqueUUID
            ) {
                accountId to OfflineSkinBinding.Empty
            } else {
                null
            }
        }.toMap()

    /** 删除账号自身绑定及其全部在线 generation。 */
    fun deleteAccountFiles(accountUniqueUUID: String) {
        val binding = bindingFile(accountUniqueUUID)
        if (binding.exists() && !binding.delete()) throw IOException("Unable to delete offline skin binding")
        val online = onlineAccountRoot(accountUniqueUUID)
        if (online.exists() && !online.deleteRecursively()) {
            throw IOException("Unable to delete online skin snapshots")
        }
    }

    /** 创建不可见的在线暂存 generation，并继承 URL 哈希缓存。 */
    fun prepareOnlineGeneration(
        ownerAccountUniqueUUID: String,
        lastSyncedAt: Long,
        urlHashes: Map<String, String>
    ): PreparedOnlineGeneration {
        val owner = safeComponent(ownerAccountUniqueUUID)
        // .incoming 与已发布 generation 隔离，扫描和 current 指针不会读到暂存内容。
        val incomingRoot = File(onlineRoot, ".incoming")
        ensureDirectory(incomingRoot)
        val generation = "${System.currentTimeMillis()}-${UUID.randomUUID()}"
        val directory = Files.createTempDirectory(incomingRoot.toPath(), "$owner-").toFile()
        return PreparedOnlineGeneration(owner, generation, directory, lastSyncedAt, urlHashes.toMutableMap())
    }

    /** 向暂存 generation 写入唯一的 ACTIVE 条目，不修改当前快照。 */
    fun writeOnlineEntry(
        prepared: PreparedOnlineGeneration,
        config: OnlineSkinConfig,
        png: ByteArray
    ): OnlineSkinEntry {
        require(config.active) { "Only the active online skin can be stored" }
        val actualHash = rawPngSha256(png)
        require(actualHash == config.hash) { "Online skin hash does not match its content" }
        val directory = File(prepared.directory, ACTIVE_ENTRY_DIRECTORY)
        check(!directory.exists()) { "An active online skin has already been written" }
        check(directory.mkdirs()) { "Unable to create online skin directory" }
        writeNewFile(File(directory, SKIN_FILE_NAME), png)
        writeNewFile(File(directory, CONFIG_FILE_NAME), encode(OnlineSkinConfig.serializer(), config))
        return OnlineSkinEntry(config, File(directory, SKIN_FILE_NAME))
    }

    /**
     * 发布完整在线 generation，并清除失效绑定。
     * current 指针是提交边界；绑定写入失败会恢复旧指针并删除新 generation。
     */
    fun commitOnlineGeneration(
        prepared: PreparedOnlineGeneration,
        bindingsToClear: Map<String, OfflineSkinBinding>
    ) {
        // 元数据与全部条目先写入暂存目录，再整体移动到 generations。
        writeNewFile(
            File(prepared.directory, GENERATION_METADATA_NAME),
            encode(
                OnlineGenerationMetadata.serializer(),
                OnlineGenerationMetadata(prepared.lastSyncedAt, prepared.urlHashes)
            )
        )
        val generationsRoot = generationsRoot(prepared.ownerAccountUniqueUUID)
        ensureDirectory(generationsRoot)
        val target = File(generationsRoot, prepared.generation)
        move(prepared.directory, target, replaceExisting = false)

        val pointerFile = currentPointerFile(prepared.ownerAccountUniqueUUID)
        val previousPointer = if (pointerFile.isFile) pointerFile.readBytes() else null
        try {
            // 指针切换后新代才可见；后续绑定失败时按原始字节恢复旧指针。
            atomicReplaceFile(
                pointerFile,
                encode(OnlineCurrentPointer.serializer(), OnlineCurrentPointer(prepared.generation))
            )
            writeBindingsAtomically(bindingsToClear)
        } catch (e: Exception) {
            try {
                restoreFile(pointerFile, previousPointer)
            } catch (rollbackError: Exception) {
                e.addSuppressed(rollbackError)
            }
            if (target.exists()) target.deleteRecursively()
            throw e
        }

        // 新指针与绑定均提交成功后回收旧代，只保留 current 指向的完整快照。
        generationsRoot.listFiles()?.forEach { generation ->
            if (generation.isDirectory && generation.name != prepared.generation) {
                generation.deleteRecursively()
            }
        }
    }

    /** 删除尚未提交的暂存 generation，不影响当前快照。 */
    fun discardOnlineGeneration(prepared: PreparedOnlineGeneration) {
        if (prepared.directory.exists()) prepared.directory.deleteRecursively()
    }

    /** 是否已有在线 current 指针。 */
    fun hasOnlineSnapshot(ownerAccountUniqueUUID: String): Boolean =
        currentPointerFile(ownerAccountUniqueUUID).isFile

    /** 读取当前已提交 generation 的同步时间；无快照时为 0。 */
    fun onlineLastSyncedAt(ownerAccountUniqueUUID: String): Long =
        currentGenerationDirectory(ownerAccountUniqueUUID)?.let { generation ->
            readGenerationMetadata(generation).lastSyncedAt
        } ?: 0L

    /** 读取当前 generation 的 URL 内容哈希缓存。 */
    fun onlineUrlHashes(ownerAccountUniqueUUID: String): Map<String, String> =
        currentGenerationDirectory(ownerAccountUniqueUUID)?.let { generation ->
            readGenerationMetadata(generation).urlHashes
        } ?: emptyMap()

    /** 返回 current generation 中唯一的 ACTIVE 条目。 */
    fun readActiveOnlineEntry(ownerAccountUniqueUUID: String): OnlineSkinEntry? {
        val generation = currentGenerationDirectory(ownerAccountUniqueUUID) ?: return null
        return readOnlineEntry(generation)
    }

    /** 列出具有已提交在线快照的属主 ID。 */
    fun onlineOwnerIds(): List<String> = onlineRoot.listFiles()
        ?.filter { it.isDirectory && !it.name.startsWith('.') && File(it, CURRENT_POINTER_NAME).isFile }
        ?.map(File::getName)
        .orEmpty()

    /** 读取在线皮肤字节并复核内容哈希。 */
    fun readOnlineBytes(entry: OnlineSkinEntry): ByteArray {
        val bytes = entry.skinFile.readBytes()
        val actualHash = rawPngSha256(bytes)
        if (actualHash != entry.config.hash) throw IOException("Online skin content hash mismatch")
        return bytes
    }

    /** 跨属主当前快照查找可复用的皮肤字节，优先指定属主。 */
    fun findOnlineBytesByHash(sha256: String, preferredOwner: String? = null): ByteArray? {
        val hash = normalizedHash(sha256)
        val owners = onlineOwnerIds().sortedByDescending { it == preferredOwner }
        owners.forEach { owner ->
            val entry = readActiveOnlineEntry(owner) ?: return@forEach
            if (entry.config.hash == hash) return readOnlineBytes(entry)
        }
        return null
    }

    private fun readOnlineEntry(generation: File): OnlineSkinEntry? {
        val directory = File(generation, ACTIVE_ENTRY_DIRECTORY)
        if (!directory.exists()) return null
        if (!directory.isDirectory) throw IOException("Invalid active online skin entry")

        val configFile = File(directory, CONFIG_FILE_NAME)
        val skinFile = File(directory, SKIN_FILE_NAME)
        if (!configFile.isFile || !skinFile.isFile) throw IOException("Incomplete online skin entry")

        val config = json.decodeFromString(OnlineSkinConfig.serializer(), configFile.readText())
        require(config.active) { "Stored online skin is not active" }
        normalizedHash(config.hash)
        if (rawPngSha256(skinFile.readBytes()) != config.hash) {
            throw IOException("Online skin content hash mismatch")
        }
        return OnlineSkinEntry(config, skinFile)
    }

    /** 解析 current 指针并确保目标 generation 目录存在 */
    private fun currentGenerationDirectory(accountUniqueUUID: String): File? {
        val pointerFile = currentPointerFile(accountUniqueUUID)
        if (!pointerFile.isFile) return null
        // 在线内容读取都经此指针解析，暂存代和已回收代不会成为离线索引的目标
        val pointer = json.decodeFromString(OnlineCurrentPointer.serializer(), pointerFile.readText())
        val generation = File(generationsRoot(accountUniqueUUID), safeComponent(pointer.generation))
        if (!generation.isDirectory) throw IOException("Missing current online skin generation")
        return generation
    }

    private fun readGenerationMetadata(generation: File): OnlineGenerationMetadata {
        val file = File(generation, GENERATION_METADATA_NAME)
        if (!file.isFile) throw IOException("Missing online generation metadata")
        return json.decodeFromString(OnlineGenerationMetadata.serializer(), file.readText())
    }

    private fun readAllBindings(): Map<String, OfflineSkinBinding> = bindingsRoot.listFiles()
        ?.filter { it.isFile && it.name.endsWith(".json") && !it.name.startsWith('.') }
        .orEmpty()
        .associate { file -> file.name.removeSuffix(".json") to readBinding(file.name.removeSuffix(".json")) }

    private fun bindingFile(accountUniqueUUID: String): File =
        File(bindingsRoot, "${safeComponent(accountUniqueUUID)}.json")

    private fun onlineAccountRoot(accountUniqueUUID: String): File =
        File(onlineRoot, safeComponent(accountUniqueUUID))

    private fun generationsRoot(accountUniqueUUID: String): File =
        File(onlineAccountRoot(accountUniqueUUID), "generations")

    private fun currentPointerFile(accountUniqueUUID: String): File =
        File(onlineAccountRoot(accountUniqueUUID), CURRENT_POINTER_NAME)

    private fun normalizedHash(sha256: String): String = sha256.lowercase(Locale.ROOT).also {
        require(SHA256_PATTERN.matches(it)) { "Invalid SHA-256 hash" }
    }

    private fun safeComponent(value: String): String {
        require(SAFE_COMPONENT_PATTERN.matches(value) && value != "." && value != "..") {
            "Unsafe storage component"
        }
        return value
    }

    private fun <T> encode(serializer: SerializationStrategy<T>, value: T): ByteArray =
        json.encodeToString(serializer, value).toByteArray(Charsets.UTF_8)
}

internal fun rawPngSha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it) }

/** 通过同目录临时文件替换目标，优先使用原子移动。 */
internal fun atomicReplaceFile(target: File, bytes: ByteArray) {
    val parent = target.parentFile ?: throw IOException("Target has no parent directory")
    ensureDirectory(parent)
    val temp = File.createTempFile(".${target.name}.", ".tmp", parent)
    try {
        writeNewFile(temp, bytes)
        move(temp, target, replaceExisting = true)
    } finally {
        if (temp.exists()) temp.delete()
    }
}

private fun restoreFile(target: File, previousBytes: ByteArray?) {
    if (previousBytes == null) {
        if (target.exists() && !target.delete()) throw IOException("Unable to roll back file")
    } else {
        atomicReplaceFile(target, previousBytes)
    }
}

private fun writeNewFile(file: File, bytes: ByteArray) {
    FileOutputStream(file, false).use { output ->
        output.write(bytes)
        output.flush()
        output.fd.sync()
    }
}

/** 优先原子移动；文件系统不支持时退回普通移动。 */
private fun move(source: File, target: File, replaceExisting: Boolean) {
    val options = buildList {
        add(StandardCopyOption.ATOMIC_MOVE)
        if (replaceExisting) add(StandardCopyOption.REPLACE_EXISTING)
    }.toTypedArray()
    try {
        Files.move(source.toPath(), target.toPath(), *options)
    } catch (_: AtomicMoveNotSupportedException) {
        if (replaceExisting) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } else {
            Files.move(source.toPath(), target.toPath())
        }
    }
}

private fun ensureDirectory(directory: File) {
    if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
        throw IOException("Unable to create directory: ${directory.absolutePath}")
    }
}
