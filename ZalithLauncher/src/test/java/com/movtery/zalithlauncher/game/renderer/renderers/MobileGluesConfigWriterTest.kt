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
import com.movtery.zalithlauncher.game.renderer.config.RendererConfigStore
import com.movtery.zalithlauncher.game.renderer.config.resolveRendererConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class MobileGluesConfigWriterTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun emptyInputDoesNothing() {
        val mgDir = temporaryFolder.newFolder()

        val result = MobileGluesConfigWriter.write(mgDir, emptyMap())

        assertEquals(MobileGluesWriteResult.Unchanged, result)
        assertFalse(File(mgDir, "config.json").exists())
    }

    @Test
    fun writesFieldsAndManagedKeysIdempotently() {
        val mgDir = temporaryFolder.newFolder()
        val fields = mapOf<String, ConfigScalar>(
            "enableANGLE" to ConfigScalar.IntValue(1),
            "enableExtTimerQuery" to ConfigScalar.IntValue(1)
        )

        assertEquals(MobileGluesWriteResult.Written, MobileGluesConfigWriter.write(mgDir, fields))
        val root = readConfig(mgDir)
        assertEquals(1, root.getValue("enableANGLE").jsonPrimitive.int)
        assertEquals(setOf("enableANGLE", "enableExtTimerQuery"), readManagedKeys(mgDir))

        assertEquals(MobileGluesWriteResult.Unchanged, MobileGluesConfigWriter.write(mgDir, fields))
    }

    @Test
    fun removesDeprecatedAndStaleKeysButPreservesUnknownKeys() {
        val mgDir = temporaryFolder.newFolder()
        File(mgDir, "config.json").writeText(
            """{"oldManaged":1,"multidrawMode":2,"multidrawDisableBackends":"compute","multidrawModeArrays":1,"hideMGEnvLevel":1}"""
        )
        File(mgDir, "launcher-keys").writeText("oldManaged\nmultidrawOrder")

        val result = MobileGluesConfigWriter.write(mgDir, emptyMap())

        assertEquals(MobileGluesWriteResult.Written, result)
        val root = readConfig(mgDir)
        assertEquals(setOf("hideMGEnvLevel"), root.keys)
        assertFalse(File(mgDir, "launcher-keys").exists())
    }

    @Test
    fun corruptConfigIsBackedUpWithoutOverwritingOlderBackup() {
        val mgDir = temporaryFolder.newFolder()
        val configFile = File(mgDir, "config.json")
        configFile.writeText("{broken")
        File(mgDir, "config.json.corrupt").writeText("older backup")

        val result = MobileGluesConfigWriter.write(
            mgDir,
            mapOf("enableANGLE" to ConfigScalar.IntValue(1))
        )

        assertEquals(MobileGluesWriteResult.Written, result)
        assertEquals("older backup", File(mgDir, "config.json.corrupt").readText())
        assertEquals("{broken", File(mgDir, "config.json.corrupt.1").readText())
        assertEquals(1, readConfig(mgDir).getValue("enableANGLE").jsonPrimitive.int)
    }

    @Test
    fun backupFailureLeavesCorruptConfigUntouched() {
        val mgDir = temporaryFolder.newFolder()
        val configFile = File(mgDir, "config.json")
        configFile.writeText("{broken")

        val result = MobileGluesConfigWriter.write(
            mgDir,
            mapOf("enableANGLE" to ConfigScalar.IntValue(1)),
            backupCopier = { _, _ -> throw IOException("backup failed") }
        )

        assertTrue(result is MobileGluesWriteResult.Failed)
        assertEquals("{broken", configFile.readText())
        assertFalse(File(mgDir, "config.json.corrupt").exists())
    }

    @Test
    fun writeFailureAfterBackupLeavesCorruptConfigUntouched() {
        val mgDir = temporaryFolder.newFolder()
        val configFile = File(mgDir, "config.json")
        configFile.writeText("{broken")
        File(mgDir, "config.json.tmp").mkdir()

        val result = MobileGluesConfigWriter.write(
            mgDir,
            mapOf("enableANGLE" to ConfigScalar.IntValue(1))
        )

        assertTrue(result is MobileGluesWriteResult.Failed)
        assertEquals("{broken", configFile.readText())
        assertEquals("{broken", File(mgDir, "config.json.corrupt").readText())
    }

    @Test
    fun launcherKeysReadFailureDoesNotOverwriteConfig() {
        val mgDir = temporaryFolder.newFolder()
        val configFile = File(mgDir, "config.json")
        val original = """{"hideMGEnvLevel":1}"""
        configFile.writeText(original)
        File(mgDir, "launcher-keys").mkdir()

        val result = MobileGluesConfigWriter.write(
            mgDir,
            mapOf("enableANGLE" to ConfigScalar.IntValue(1))
        )

        assertTrue(result is MobileGluesWriteResult.Failed)
        assertEquals(original, configFile.readText())
    }

    @Test
    fun disablingExceptionRemovesJsonKeyThroughResolverAndWriter() {
        val mgDir = temporaryFolder.newFolder()
        val store = MemoryRendererConfigStore()
        val entryId = "multidrawOrderArrays"
        store.putEnabled("renderer", entryId, true)
        val enabledConfig = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
        MobileGluesConfigWriter.write(mgDir, enabledConfig.jsonFields)
        assertTrue(readConfig(mgDir).containsKey(entryId))
        assertTrue(readManagedKeys(mgDir).contains(entryId))

        store.putEnabled("renderer", entryId, false)
        val disabledConfig = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
        MobileGluesConfigWriter.write(mgDir, disabledConfig.jsonFields)

        assertFalse(readConfig(mgDir).containsKey(entryId))
        assertFalse(readManagedKeys(mgDir).contains(entryId))
    }

    private fun readConfig(mgDir: File): JsonObject =
        Json.parseToJsonElement(File(mgDir, "config.json").readText()) as JsonObject

    private fun readManagedKeys(mgDir: File): Set<String> =
        File(mgDir, "launcher-keys").readLines().filterTo(mutableSetOf()) { it.isNotBlank() }

    private class MemoryRendererConfigStore : RendererConfigStore {
        private val values = mutableMapOf<Pair<String, String>, ConfigScalar>()
        private val enabled = mutableMapOf<Pair<String, String>, Boolean>()

        override fun getValue(rendererId: String, entryId: String): ConfigScalar? = values[rendererId to entryId]

        override fun putValue(rendererId: String, entryId: String, value: ConfigScalar) {
            values[rendererId to entryId] = value
        }

        override fun getEnabled(rendererId: String, entryId: String): Boolean? = enabled[rendererId to entryId]

        override fun putEnabled(rendererId: String, entryId: String, enabled: Boolean) {
            this.enabled[rendererId to entryId] = enabled
        }

        override fun removeValue(rendererId: String, entryId: String) {
            values.remove(rendererId to entryId)
        }

        override fun removeEntry(rendererId: String, entryId: String) {
            values.remove(rendererId to entryId)
            enabled.remove(rendererId to entryId)
        }

        override fun removeRenderer(rendererId: String) {
            values.keys.removeAll { it.first == rendererId }
            enabled.keys.removeAll { it.first == rendererId }
        }

        override fun keys(rendererId: String): Set<String> =
            (values.keys + enabled.keys).filter { it.first == rendererId }.mapTo(mutableSetOf()) { it.second }
    }
}
