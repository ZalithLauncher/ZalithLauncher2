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

package com.movtery.zalithlauncher.components.jre

import com.movtery.zalithlauncher.game.addons.mirror.mapBMCLMirrorUrls
import com.movtery.zalithlauncher.game.download.engine.Fetcher
import com.movtery.zalithlauncher.game.download.game.parseLibraryComponents
import com.movtery.zalithlauncher.game.version.installed.uniqueLibraries
import com.movtery.zalithlauncher.game.versioninfo.models.GameManifest
import com.movtery.zalithlauncher.path.LibPath
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.device.Architecture
import com.movtery.zalithlauncher.utils.file.extractEntryToFile
import com.movtery.zalithlauncher.utils.logging.Logger
import com.movtery.zalithlauncher.utils.network.fetchStringFromUrls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile

private const val TAG = "JnaNativeDownloader"
private const val JNA_MAVEN_ROOT = "https://repo1.maven.org/maven2/net/java/dev/jna/jna"
private val SHA1_PATTERN = Regex("(?i)\\b[0-9a-f]{40}\\b")

internal fun findJnaLibraryVersion(gameManifest: GameManifest): String? {
    return gameManifest.libraries?.find { library ->
        library.name.startsWith("net.java.dev.jna:jna:")
    }?.let { library ->
        parseLibraryComponents(library.name).version
    }
}

/** @return 按启动清单的合并去重规则选取的 JNA 版本 */
internal fun resolveJnaLibraryVersion(gameManifests: List<GameManifest>): String? {
    val mergedManifest = GameManifest().apply {
        libraries = gameManifests.flatMap { it.libraries.orEmpty() }
    }
    return findJnaLibraryVersion(uniqueLibraries(mergedManifest))
}

suspend fun ensureJnaNative(gameManifests: List<GameManifest>) {
    val libraryVersion = resolveJnaLibraryVersion(gameManifests) ?: return

    // 查找启动器内置的 JNA
    val abi = Architecture.archAsStringAndroid(Architecture.getDeviceArchitecture())
    findJnaNativeDir(LibPath.JNA, libraryVersion)?.let { dir ->
        Logger.debug(TAG, "Using bundled JNA native: ${dir.absolutePath}")
        return
    }

    // 查找运行时下载补齐的 JNA
    val downloadRoot = File(LibPath.JNA_DOWNLOADS, abi)
    findJnaNativeDir(downloadRoot, libraryVersion)?.let { dir ->
        Logger.debug(TAG, "Using downloaded JNA native: ${dir.absolutePath}")
        return
    }

    /*
    * FIXME: Mojang 暂时只对 Windows 平台的库打补丁，其余库暂不影响，后续可能变更命名方式或库不兼容
    *        此处暂时认定 Android 端仍有效，映射回 jna 官方库下载使用
    */
    val nativeVersion = resolveJnaNativeVersion(libraryVersion)
    val aarUrl = "$JNA_MAVEN_ROOT/$nativeVersion/jna-$nativeVersion.aar"
    val aarFile = File(PathManager.DIR_CACHE_GAME_DOWNLOADER, "jna/jna-$nativeVersion.aar")
    downloadJnaNative(
        libraryVersion = libraryVersion,
        abi = abi,
        aarFile = aarFile,
        downloadRoot = downloadRoot,
        aarUrls = aarUrl.mapBMCLMirrorUrls()
    )
    Logger.info(TAG, "JNA native prepared: $libraryVersion -> $nativeVersion ($abi)")
}

internal suspend fun downloadJnaNative(
    libraryVersion: String,
    abi: String,
    aarFile: File,
    downloadRoot: File,
    aarUrls: List<String>
) {
    // 拉取 jna 的 sha1
    val sha1 = fetchStringFromUrls(aarUrls.map { "$it.sha1" }).let { response ->
        SHA1_PATTERN.find(response)?.value
            ?: throw IOException("Invalid SHA-1 response for JNA AAR: $libraryVersion")
    }
    Fetcher.downloadFile(
        urls = aarUrls,
        targetFile = aarFile,
        sha1 = sha1
    )

    val targetDir = File(downloadRoot, resolveJnaNativeVersion(libraryVersion))
    withContext(Dispatchers.IO) {
        installJnaNativeFromAar(
            aarFile = aarFile,
            abi = abi,
            targetDir = targetDir
        )
    }
    if (findJnaNativeDir(downloadRoot, libraryVersion) == null) {
        throw IOException("JNA native library was not installed correctly: $libraryVersion ($abi)")
    }
}

internal fun installJnaNativeFromAar(aarFile: File, abi: String, targetDir: File) {
    Files.createDirectories(targetDir.toPath())
    val target = File(targetDir, "libjnidispatch.so")
    val staging = Files.createTempFile(targetDir.toPath(), "libjnidispatch-", ".tmp").toFile()
    try {
        try {
            ZipFile(aarFile).use { zip ->
                zip.extractEntryToFile("jni/$abi/libjnidispatch.so", staging)
            }
        } catch (e: IllegalArgumentException) {
            throw IOException("Unable to extract JNA native for $abi from ${aarFile.name}", e)
        }
        if (staging.length() == 0L) {
            throw IOException("Extracted JNA native is empty for $abi")
        }
        moveNative(staging, target)
    } finally {
        if (staging.exists()) staging.delete()
    }
}

private fun moveNative(source: File, target: File) {
    try {
        Files.move(
            source.toPath(),
            target.toPath(),
            StandardCopyOption.ATOMIC_MOVE,
            StandardCopyOption.REPLACE_EXISTING
        )
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } catch (_: UnsupportedOperationException) {
        Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}
