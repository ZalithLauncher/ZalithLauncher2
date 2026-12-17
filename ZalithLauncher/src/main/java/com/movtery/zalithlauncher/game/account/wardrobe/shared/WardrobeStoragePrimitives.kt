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

package com.movtery.zalithlauncher.game.account.wardrobe.shared

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Locale
import kotlinx.serialization.json.Json

internal val wardrobeJson: Json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    classDiscriminator = "type"
}

private val SHA256_PATTERN = Regex("[0-9a-f]{64}")
private val SAFE_COMPONENT_PATTERN = Regex("[0-9A-Za-z][0-9A-Za-z._-]{0,127}")

/** 校验并规范化 SHA-256（小写），非法时抛出。 */
internal fun normalizedSha256(sha256: String): String = sha256.lowercase(Locale.ROOT).also {
    require(SHA256_PATTERN.matches(it)) { "Invalid SHA-256 hash" }
}

/** 校验存储路径组件安全，非法时抛出。 */
internal fun safeStorageComponent(value: String): String {
    require(SAFE_COMPONENT_PATTERN.matches(value) && value != "." && value != "..") {
        "Unsafe storage component"
    }
    return value
}

internal fun rawPngSha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it) }

/** 通过同目录临时文件替换目标，优先使用原子移动。 */
internal fun atomicReplaceFile(target: File, bytes: ByteArray) {
    val parent = target.parentFile ?: throw IOException("Target has no parent directory")
    ensureWardrobeDirectory(parent)
    val temp = File.createTempFile(".${target.name}.", ".tmp", parent)
    try {
        writeNewWardrobeFile(temp, bytes)
        moveWardrobeFile(temp, target, replaceExisting = true)
    } finally {
        if (temp.exists()) temp.delete()
    }
}

/** 按原始字节回滚目标文件；无原始字节时删除。回滚失败并入原异常。 */
internal fun restoreWardrobeFile(target: File, previousBytes: ByteArray?, cause: Exception) {
    try {
        if (previousBytes == null) {
            if (target.exists() && !target.delete()) throw IOException("Unable to roll back file")
        } else {
            atomicReplaceFile(target, previousBytes)
        }
    } catch (rollbackError: Exception) {
        cause.addSuppressed(rollbackError)
    }
}

internal fun writeNewWardrobeFile(file: File, bytes: ByteArray) {
    FileOutputStream(file, false).use { output ->
        output.write(bytes)
        output.flush()
        output.fd.sync()
    }
}

/** 优先原子移动；文件系统不支持时退回普通移动。 */
internal fun moveWardrobeFile(source: File, target: File, replaceExisting: Boolean) {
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

internal fun ensureWardrobeDirectory(directory: File) {
    if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
        throw IOException("Unable to create directory: ${directory.absolutePath}")
    }
}
