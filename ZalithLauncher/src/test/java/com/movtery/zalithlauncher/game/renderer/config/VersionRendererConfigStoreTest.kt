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

package com.movtery.zalithlauncher.game.renderer.config

import com.movtery.zalithlauncher.game.plugin.renderer_v2.data.RendererEnvConfig
import com.movtery.zalithlauncher.game.version.installed.getZalithVersionPath
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class VersionRendererConfigStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var versionFolder: File

    @Before
    fun setUp() {
        versionFolder = temporaryFolder.newFolder("version")
    }

    @Test
    fun valuesAndEnabledRoundTrip() {
        val store = newStore()
        store.putValue("renderer", "string", ConfigScalar.StringValue("value"))
        store.putValue("renderer", "boolean", ConfigScalar.BooleanValue(true))
        store.putValue("renderer", "int", ConfigScalar.IntValue(2))
        store.putValue("renderer", "double", ConfigScalar.DoubleValue(1.5))
        store.putEnabled("renderer", "flag", true)

        val reloaded = newStore()
        assertEquals(ConfigScalar.StringValue("value"), reloaded.getValue("renderer", "string"))
        assertEquals(ConfigScalar.BooleanValue(true), reloaded.getValue("renderer", "boolean"))
        assertEquals(ConfigScalar.IntValue(2), reloaded.getValue("renderer", "int"))
        assertEquals(ConfigScalar.DoubleValue(1.5), reloaded.getValue("renderer", "double"))
        assertEquals(true, reloaded.getEnabled("renderer", "flag"))
        assertEquals("1", configRoot()["formatVersion"]!!.jsonPrimitive.content)
        assertTrue("values" in rendererEntry("renderer"))
        assertTrue("enabled" in rendererEntry("renderer"))
        assertFalse(tempFile().exists())
    }

    @Test
    fun storedConfigWithoutVersionIsUpgraded() {
        writeConfig("""{"renderers":{"renderer":{"values":{"enableANGLE":2},"enabled":{}}}}""")

        val store = newStore()

        assertEquals(ConfigScalar.IntValue(2), store.getValue("renderer", "enableANGLE"))
        assertEquals("1", configRoot()["formatVersion"]!!.jsonPrimitive.content)
    }

    @Test
    fun legacyConfigMigratesRendererIdsAndChecks() {
        writeConfig(
            """{"renderers":{"legacy-renderer":{"envs":{"enableANGLE":"2","customFlag":"false"},"checks":{"customFlag":true}}}}"""
        )

        val store = newStore()

        assertEquals(ConfigScalar.StringValue("2"), store.getValue("current-renderer", "enableANGLE"))
        assertEquals(ConfigScalar.StringValue("false"), store.getValue("current-renderer", "customFlag"))
        assertEquals(true, store.getEnabled("current-renderer", "customFlag"))
        assertEquals("1", configRoot()["formatVersion"]!!.jsonPrimitive.content)
        assertTrue("values" in rendererEntry("current-renderer"))
        assertTrue("enabled" in rendererEntry("current-renderer"))
    }

    @Test
    fun corruptConfigCreatesNumberedBackupBeforeRebuild() {
        val original = """{"formatVersion":1,"renderers":"""
        writeConfig(original)
        backupFile("corrupt").writeText("old-backup")
        val store = newStore()

        assertEquals("old-backup", backupFile("corrupt").readText())
        assertEquals(original, backupFile("corrupt.1").readText())

        store.putValue("renderer", "enableANGLE", ConfigScalar.IntValue(2))
        newStore()
        assertEquals("1", configRoot()["formatVersion"]!!.jsonPrimitive.content)
        assertEquals(ConfigScalar.IntValue(2), newStore().getValue("renderer", "enableANGLE"))
        assertEquals(original, backupFile("corrupt.1").readText())
    }

    @Test
    fun backupFailureBlocksEveryLaterWrite() {
        val original = "{broken"
        writeConfig(original)
        val store = newStore { _, _ -> throw IOException("Injected backup failure") }

        store.putValue("renderer", "enableANGLE", ConfigScalar.IntValue(2))
        store.putEnabled("renderer", "flag", true)
        newStore { _, _ -> throw IOException("Injected backup failure") }

        assertEquals(original, readConfig())
        assertFalse(tempFile().exists())
    }

    @Test
    fun futureFormatVersionStaysUntouched() {
        val original = """{"formatVersion":99,"renderers":{},"futureField":{"x":1}}"""
        writeConfig(original)
        val store = newStore()

        store.putValue("renderer", "enableANGLE", ConfigScalar.IntValue(2))
        store.putEnabled("renderer", "flag", true)
        newStore()

        assertEquals(original, readConfig())
        assertFalse(backupFile("corrupt").exists())
        assertFalse(tempFile().exists())
    }

    @Test
    fun stringFormatVersionUsesCorruptBackup() {
        val original = """{"formatVersion":"1","renderers":{}}"""
        writeConfig(original)

        newStore()

        assertEquals(original, backupFile("corrupt").readText())
    }

    @Test
    fun nullFormatVersionUsesCorruptBackup() {
        val original = """{"formatVersion":null,"renderers":{}}"""
        writeConfig(original)

        newStore()

        assertEquals(original, backupFile("corrupt").readText())
    }

    @Test
    fun jsonNullEntryValueReadsAsMissing() {
        writeConfig("""{"formatVersion":1,"renderers":{"renderer":{"values":{"nullable":null},"enabled":{}}}}""")

        val store = newStore()

        assertNull(store.getValue("renderer", "nullable"))
    }

    private fun newStore(
        backupCopier: ((File, File) -> Unit)? = null
    ): VersionRendererConfigStore {
        val legacyIds = mapOf("legacy-renderer" to "current-renderer")
        return if (backupCopier == null) {
            VersionRendererConfigStore(versionFolder, legacyIds)
        } else {
            VersionRendererConfigStore(versionFolder, legacyIds, backupCopier)
        }
    }

    private fun writeConfig(content: String) {
        configFile().writeText(content)
    }

    private fun readConfig(): String = configFile().readText()

    private fun configRoot(): JsonObject = Json.parseToJsonElement(readConfig()).jsonObject

    private fun rendererEntry(rendererId: String): JsonObject =
        configRoot()["renderers"]!!.jsonObject.getValue(rendererId).jsonObject

    private fun configFile(): File {
        val folder = getZalithVersionPath(versionFolder)
        folder.mkdirs()
        return File(folder, RendererEnvConfig.CONFIG_FILE_NAME)
    }

    private fun backupFile(suffix: String): File = configFile().resolveSibling("renderer.config.$suffix")

    private fun tempFile(): File = configFile().resolveSibling("renderer.config.tmp")
}
