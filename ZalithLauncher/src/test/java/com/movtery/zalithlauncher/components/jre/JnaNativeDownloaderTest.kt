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

import com.movtery.zalithlauncher.components.ComponentFile
import com.movtery.zalithlauncher.components.verifyComponentDirectory
import com.movtery.zalithlauncher.game.download.engine.AllSourcesFailedException
import com.movtery.zalithlauncher.game.versioninfo.models.GameManifest
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class JnaNativeDownloaderTest {
    private val servers = mutableListOf<MockWebServer>()
    private var workDir: File? = null

    @After
    fun tearDown() {
        servers.forEach { runCatching { it.close() } }
        workDir?.takeIf { it.exists() }?.deleteRecursively()
    }

    @Test
    fun `higher parent jna version wins over lower child version`() {
        val parent = manifest("5.19.1")
        val child = manifest("5.13.0")

        assertEquals("5.19.1", resolveJnaLibraryVersion(listOf(parent, child)))
    }

    @Test
    fun `higher child jna version wins over lower parent version`() {
        val parent = manifest("5.13.0")
        val child = manifest("5.19.1")

        assertEquals("5.19.1", resolveJnaLibraryVersion(listOf(parent, child)))
    }

    @Test
    fun `highest declaration wins within the same manifest`() {
        val gameManifest = manifest("5.13.0", "5.19.1-mojang", "5.17.0")

        assertEquals("5.19.1-mojang", resolveJnaLibraryVersion(listOf(gameManifest)))
    }

    @Test
    fun `different rules preserve the launch declaration order`() {
        val parent = GameManifest().apply {
            libraries = listOf(library("5.13.0", GameManifest.Action.ALLOW))
        }
        val child = GameManifest().apply {
            libraries = listOf(library("5.19.1", GameManifest.Action.DISALLOW))
        }

        assertEquals("5.13.0", resolveJnaLibraryVersion(listOf(parent, child)))
    }

    @Test
    fun `missing jna declaration returns null`() {
        assertNull(resolveJnaLibraryVersion(emptyList()))
        assertNull(resolveJnaLibraryVersion(listOf(manifest())))
    }

    @Test
    fun `downloads verified aar and extracts the requested abi`() = runBlocking<Unit> {
        val nativeBytes = "android-native".toByteArray()
        val aarBytes = aar(
            "jni/arm64-v8a/libjnidispatch.so" to nativeBytes,
            "jni/x86/libjnidispatch.so" to "wrong-abi".toByteArray()
        )
        val server = startServer { request ->
            when (request.target) {
                "/jna.aar" -> response(200, aarBytes)
                "/jna.aar.sha1" -> response(200, sha1(aarBytes).toByteArray())
                else -> response(404, ByteArray(0))
            }
        }
        val dir = newWorkDir()

        downloadJnaNative(
            libraryVersion = "5.19.1-mojang",
            abi = "arm64-v8a",
            aarFile = File(dir, "jna.aar"),
            downloadRoot = File(dir, "downloads"),
            aarUrls = listOf(server.url("/jna.aar").toString())
        )

        val target = File(dir, "downloads/5.19.1/libjnidispatch.so")
        assertArrayEquals(nativeBytes, target.readBytes())
    }

    @Test
    fun `all failed sources are propagated without a target native`() = runBlocking<Unit> {
        val aarBytes = aar("jni/arm64-v8a/libjnidispatch.so" to "native".toByteArray())
        val server = startServer { request ->
            if (request.target.endsWith(".sha1")) {
                response(200, sha1(aarBytes).toByteArray())
            } else {
                response(404, ByteArray(0))
            }
        }
        val dir = newWorkDir()

        assertThrows(AllSourcesFailedException::class.java) {
            runBlocking {
                downloadJnaNative(
                    libraryVersion = "5.19.1-mojang",
                    abi = "arm64-v8a",
                    aarFile = File(dir, "jna.aar"),
                    downloadRoot = File(dir, "downloads"),
                    aarUrls = listOf(
                        server.url("/one.aar").toString(),
                        server.url("/two.aar").toString()
                    )
                )
            }
        }

        assertFalse(File(dir, "downloads/5.19.1/libjnidispatch.so").exists())
    }

    @Test
    fun `sha mismatch does not produce a target native`() = runBlocking<Unit> {
        val aarBytes = aar("jni/arm64-v8a/libjnidispatch.so" to "native".toByteArray())
        val server = startServer { request ->
            when (request.target) {
                "/jna.aar" -> response(200, aarBytes)
                "/jna.aar.sha1" -> response(200, "0".repeat(40).toByteArray())
                else -> response(404, ByteArray(0))
            }
        }
        val dir = newWorkDir()

        assertThrows(AllSourcesFailedException::class.java) {
            runBlocking {
                downloadJnaNative(
                    libraryVersion = "5.19.1-mojang",
                    abi = "arm64-v8a",
                    aarFile = File(dir, "jna.aar"),
                    downloadRoot = File(dir, "downloads"),
                    aarUrls = listOf(server.url("/jna.aar").toString())
                )
            }
        }

        assertFalse(File(dir, "downloads/5.19.1/libjnidispatch.so").exists())
    }

    @Test
    fun `missing entry preserves the existing native`() {
        val dir = newWorkDir()
        val aarFile = File(dir, "jna.aar").apply {
            writeBytes(aar("jni/x86/libjnidispatch.so" to "wrong-abi".toByteArray()))
        }
        val targetDir = File(dir, "downloads/5.19.1")
        val target = File(targetDir, "libjnidispatch.so").apply {
            parentFile?.mkdirs()
            writeText("existing")
        }

        assertThrows(IOException::class.java) {
            installJnaNativeFromAar(aarFile, "arm64-v8a", targetDir)
        }

        assertEquals("existing", target.readText())
        assertEquals(1, targetDir.listFiles()?.size)
    }

    @Test
    fun `empty entry is rejected without a target native`() {
        val dir = newWorkDir()
        val aarFile = File(dir, "jna.aar").apply {
            writeBytes(aar("jni/arm64-v8a/libjnidispatch.so" to ByteArray(0)))
        }
        val targetDir = File(dir, "downloads/5.19.1")

        assertThrows(IOException::class.java) {
            installJnaNativeFromAar(aarFile, "arm64-v8a", targetDir)
        }

        assertFalse(File(targetDir, "libjnidispatch.so").exists())
    }

    @Test
    fun `download cache does not affect bundled component verification`() = runBlocking<Unit> {
        val dir = newWorkDir()
        val bundledRoot = File(dir, "jna")
        val bundled = File(bundledRoot, "5.19.1/libjnidispatch.so").apply {
            parentFile?.mkdirs()
            writeText("bundled")
        }
        val downloaded = File(dir, "downloads/arm64-v8a/5.19.1/libjnidispatch.so").apply {
            parentFile?.mkdirs()
            writeText("downloaded")
        }
        val expected = ComponentFile(
            assetPath = "unused",
            outputPath = "5.19.1/libjnidispatch.so",
            size = bundled.length(),
            sha1 = sha1(bundled.readBytes())
        )

        assertTrue(verifyComponentDirectory(bundledRoot, listOf(expected)))
        assertTrue(downloaded.isFile)
    }

    private fun manifest(vararg versions: String): GameManifest {
        return GameManifest().apply {
            libraries = versions.map { version -> library(version) }
        }
    }

    private fun library(version: String, action: GameManifest.Action? = null): GameManifest.Library {
        return GameManifest.Library().apply {
            name = "net.java.dev.jna:jna:$version"
            if (action != null) {
                rules = listOf(GameManifest.Rule().apply { this.action = action })
            }
        }
    }

    private fun startServer(handler: (RecordedRequest) -> MockResponse): MockWebServer {
        return MockWebServer().also { server ->
            server.dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse = handler(request)
            }
            server.start()
            servers.add(server)
        }
    }

    private fun response(code: Int, body: ByteArray): MockResponse {
        return MockResponse.Builder()
            .code(code)
            .body(Buffer().write(body))
            .build()
    }

    private fun newWorkDir(): File {
        return Files.createTempDirectory("jna-download-test").toFile().also { workDir = it }
    }

    private fun aar(vararg entries: Pair<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (path, bytes) ->
                zip.putNextEntry(ZipEntry(path))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun sha1(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-1").digest(bytes)
            .joinToString(separator = "") { "%02x".format(it) }
    }
}
