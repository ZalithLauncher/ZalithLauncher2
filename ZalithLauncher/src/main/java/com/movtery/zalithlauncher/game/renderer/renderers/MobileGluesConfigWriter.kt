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

package com.movtery.zalithlauncher.game.renderer.renderers

import com.movtery.zalithlauncher.game.renderer.config.ConfigScalar
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal sealed interface MobileGluesWriteResult {
    data object Unchanged : MobileGluesWriteResult
    data object Written : MobileGluesWriteResult
    data class Failed(val error: Throwable) : MobileGluesWriteResult
}

/** 合并并持久化 MobileGlues 原生配置，参考 MobileGlues 插件（https://github.com/MobileGL-Dev/MobileGlues-plugin/blob/60bf5134cb853db98d5c0071a803616892166232/app/src/main/java/com/fcl/plugin/mobileglues/settings/MGConfigCodec.kt） */
internal object MobileGluesConfigWriter {
    private val deprecatedKeys = setOf(
        "multidrawMode",
        "multidrawDisableBackends",
        "multidrawModeArrays",
        "multidrawModeElements",
        "multidrawModeElementsBaseVertex",
        "multidrawModeArraysIndirect",
        "multidrawModeElementsIndirect"
    )

    fun write(
        mgDir: File,
        fields: Map<String, ConfigScalar>,
        backupCopier: (File, File) -> Unit = ::copyFile
    ): MobileGluesWriteResult {
        val managedKeysFile = File(mgDir, "launcher-keys")
        if (managedKeysFile.exists() && !managedKeysFile.isFile) {
            return MobileGluesWriteResult.Failed(
                IllegalStateException("MobileGlues launcher-keys is not a regular file")
            )
        }
        val previousKeys = if (managedKeysFile.isFile) {
            val result = runCatching {
                managedKeysFile.readLines().filterTo(mutableSetOf()) { it.isNotBlank() }
            }
            if (result.isFailure) {
                return MobileGluesWriteResult.Failed(result.exceptionOrNull()!!)
            }
            result.getOrThrow()
        } else emptySet()
        val currentKeys = fields.keys
        val configFile = File(mgDir, "config.json")
        val oldText = if (configFile.isFile) runCatching { configFile.readText() }.getOrNull() else null
        if (oldText == null && !configFile.isFile && previousKeys.isEmpty() && currentKeys.isEmpty()) {
            return MobileGluesWriteResult.Unchanged
        }

        var corrupted = false
        val oldObject = if (oldText == null) {
            corrupted = configFile.isFile
            JsonObject(emptyMap())
        } else {
            runCatching { Json.parseToJsonElement(oldText) as? JsonObject }
                .getOrNull()
                ?: run {
                    corrupted = true
                    JsonObject(emptyMap())
                }
        }
        if (corrupted) {
            val failure = backupCorruptedConfig(configFile, mgDir, backupCopier)
            if (failure != null) return failure
        }

        val merged = LinkedHashMap<String, JsonElement>(oldObject)
        previousKeys.filter { it !in currentKeys }.forEach(merged::remove)
        deprecatedKeys.forEach(merged::remove)
        fields.forEach { (key, value) -> merged[key] = value.toJsonElement() }

        val newText = Json.encodeToString(JsonObject.serializer(), JsonObject(merged))
        var changed = corrupted || newText != oldText
        if (changed) {
            val error = writeFileAtomically(configFile, newText).exceptionOrNull()
            if (error != null) return MobileGluesWriteResult.Failed(error)
        }

        if (currentKeys != previousKeys) {
            val keysError = if (currentKeys.isEmpty()) {
                if (managedKeysFile.exists() && !managedKeysFile.delete()) {
                    IllegalStateException("Failed to delete MobileGlues launcher-keys")
                } else null
            } else {
                writeFileAtomically(managedKeysFile, currentKeys.sorted().joinToString("\n")).exceptionOrNull()
            }
            if (keysError != null) {
                return MobileGluesWriteResult.Failed(keysError)
            }
            changed = true
        }

        return if (changed) MobileGluesWriteResult.Written else MobileGluesWriteResult.Unchanged
    }

    private fun backupCorruptedConfig(
        configFile: File,
        mgDir: File,
        backupCopier: (File, File) -> Unit
    ): MobileGluesWriteResult.Failed? {
        return runCatching {
            var index = 0
            var backup: File
            do {
                val suffix = if (index == 0) "corrupt" else "corrupt.$index"
                backup = File(mgDir, "config.json.$suffix")
                index++
            } while (backup.exists())
            backupCopier(configFile, backup)
        }.exceptionOrNull()?.let(MobileGluesWriteResult::Failed)
    }

    private fun copyFile(source: File, target: File) {
        Files.copy(source.toPath(), target.toPath())
    }

    private fun ConfigScalar.toJsonElement() = when (this) {
        is ConfigScalar.StringValue -> JsonPrimitive(value)
        is ConfigScalar.BooleanValue -> JsonPrimitive(value)
        is ConfigScalar.IntValue -> JsonPrimitive(value)
        is ConfigScalar.DoubleValue -> JsonPrimitive(value)
    }

    private fun writeFileAtomically(file: File, content: String): Result<Unit> {
        val tmpFile = File(file.absoluteFile.parentFile, "${file.name}.tmp")
        return runCatching {
            val parent = requireNotNull(file.absoluteFile.parentFile)
            if (!parent.isDirectory) parent.mkdirs()
            FileOutputStream(tmpFile).use { stream ->
                stream.write(content.toByteArray())
                stream.fd.sync()
            }
            runCatching {
                Files.move(
                    tmpFile.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            }.getOrElse {
                Files.move(tmpFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            Unit
        }.onFailure {
            tmpFile.delete()
        }
    }
}
