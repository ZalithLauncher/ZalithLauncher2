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

import com.movtery.zalithlauncher.game.renderer.renderers.MobileGluesRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderedChoiceEntryTest {
    private val globalEntry = orderedEntry(
        "native", "multiindirect", "multibasevertex", "multiarrays",
        "indirect", "basevertex", "unroll", "compute"
    )

    @Test
    fun keepsDefaultOrder() {
        assertEquals(globalEntry.defaultValue, globalEntry.coerce(globalEntry.defaultValue))
    }

    @Test
    fun removesDuplicatesAndUnknownValuesAndAppendsMissingValues() {
        val value = globalEntry.coerce(
            ConfigScalar.StringValue("compute,native,unknown,compute,multiarrays")
        )

        assertEquals(
            "compute,native,multiarrays,multiindirect,multibasevertex,indirect,basevertex,unroll",
            value.asString()
        )
    }

    @Test
    fun normalizesBackendSeparatorsAndNames() {
        val value = globalEntry.coerce(
            ConfigScalar.StringValue("Multi_Arrays; multi-indirect;UN\tROLL")
        )

        assertEquals(
            "multiarrays,multiindirect,unroll,native,multibasevertex,indirect,basevertex,compute",
            value.asString()
        )
    }

    @Test
    fun functionEntryRejectsBackendsItDoesNotImplement() {
        val entry = orderedEntry("multiarrays", "multiindirect", "unroll")

        val value = entry.coerce(
            ConfigScalar.StringValue("compute,multiindirect,basevertex")
        )

        assertEquals("multiindirect,multiarrays,unroll", value.asString())
    }

    @Test
    fun enablingEntryWithoutEditingValueStillWritesJson() {
        val store = MemoryRendererConfigStore()
        val entry = globalEntry.copy(defaultEnabled = false)
        store.putEnabled("renderer", entry.id, true)

        val config = resolveRendererConfig(
            rendererId = "renderer",
            spec = RendererConfigSpec(listOf(entry)),
            globalStore = store
        )

        assertTrue(config.jsonFields.containsKey(entry.id))
        assertEquals(entry.defaultValue, config.jsonFields[entry.id])
    }

    @Test
    fun disabledEntryDoesNotWriteJson() {
        val store = MemoryRendererConfigStore()
        val entry = globalEntry.copy(defaultEnabled = false)
        store.putEnabled("renderer", entry.id, false)

        val config = resolveRendererConfig(
            rendererId = "renderer",
            spec = RendererConfigSpec(listOf(entry)),
            globalStore = store
        )

        assertFalse(config.jsonFields.containsKey(entry.id))
    }

    @Test
    fun mobileGluesWritesDefaultsExceptDefaultGlobalMultidrawOrder() {
        val store = MemoryRendererConfigStore()

        val config = resolveRendererConfig(
            rendererId = "renderer",
            spec = MobileGluesRenderer.configSpec,
            globalStore = store
        )

        assertEquals(ConfigScalar.IntValue(1), config.jsonFields["enableANGLE"])
        assertEquals(ConfigScalar.IntValue(1), config.jsonFields["enableExtTimerQuery"])
        assertEquals(ConfigScalar.IntValue(32), config.jsonFields["maxGlslCacheSize"])
        assertFalse(config.jsonFields.containsKey("multidrawOrder"))
        assertEquals("1", config.environment["MG_COUNT_LAUNCH"])
        assertFalse(config.entries.any { it.entry.id == "MG_COUNT_LAUNCH" })
    }

    @Test
    fun mobileGluesExplicitAngleValuesOverrideNewDefault() {
        val globalStore = MemoryRendererConfigStore()
        val versionStore = MemoryRendererConfigStore()
        globalStore.putValue("renderer", "enableANGLE", ConfigScalar.IntValue(0))

        val angleEntry = MobileGluesRenderer.configSpec.entries.single { it.id == "enableANGLE" }
        val globalConfig = resolveEntry(
            rendererId = "renderer",
            entry = angleEntry,
            localStore = versionStore,
            globalStore = globalStore
        )
        assertEquals(ConfigScalar.IntValue(0), globalConfig.value)

        versionStore.putValue("renderer", "enableANGLE", ConfigScalar.IntValue(1))
        val versionConfig = resolveEntry(
            rendererId = "renderer",
            entry = angleEntry,
            localStore = versionStore,
            globalStore = globalStore
        )
        assertEquals(ConfigScalar.IntValue(1), versionConfig.value)
    }

    @Test
    fun mobileGluesSfpewLayerSwitchIsStoredButNotExported() {
        val store = MemoryRendererConfigStore()

        val default = resolveRendererConfig(
            rendererId = "renderer",
            spec = MobileGluesRenderer.configSpec,
            globalStore = store
        )
        assertEquals(true, default.sfpewLayerEnabled)
        // 开关只属于启动器，不进 config.json，也不产出环境变量
        assertFalse(default.jsonFields.containsKey("sfpewLayer"))
        assertFalse(default.environment.containsKey("sfpewLayer"))

        store.putValue("renderer", "sfpewLayer", ConfigScalar.BooleanValue(false))
        val disabled = resolveRendererConfig(
            rendererId = "renderer",
            spec = MobileGluesRenderer.configSpec,
            globalStore = store
        )
        assertEquals(false, disabled.sfpewLayerEnabled)
    }

    @Test
    fun mobileGluesUsesOfficialBackendSetsAndDefaultOrders() {
        val expected = mapOf(
            "multidrawOrder" to listOf(
                "native", "multiindirect", "multibasevertex", "multiarrays",
                "indirect", "basevertex", "unroll", "compute"
            ),
            "multidrawOrderArrays" to listOf("multiarrays", "multiindirect", "unroll"),
            "multidrawOrderElements" to listOf(
                "multiarrays", "multiindirect", "multibasevertex", "indirect", "unroll"
            ),
            "multidrawOrderElementsBaseVertex" to listOf(
                "multibasevertex", "multiindirect", "indirect", "basevertex", "unroll", "compute"
            ),
            "multidrawOrderArraysIndirect" to listOf("multiindirect", "indirect"),
            "multidrawOrderElementsIndirect" to listOf("multiindirect", "indirect")
        )
        val entries = MobileGluesRenderer.configSpec.entries.filterIsInstance<OrderedChoiceEntry>()
            .associateBy { it.id }

        assertEquals(expected.keys, entries.keys)
        expected.forEach { (id, order) ->
            val entry = entries.getValue(id)
            assertEquals(order.joinToString(","), entry.defaultValue.value)
            assertEquals(order.toSet(), entry.options.mapTo(mutableSetOf()) { it.value.asString() })
        }
    }

    @Test
    fun enabledExceptionsExpandCustomGlobalOrder() {
        val store = MemoryRendererConfigStore()
        store.putValue(
            "renderer",
            "multidrawOrder",
            ConfigScalar.StringValue(
                "compute,native,indirect,multiindirect,multibasevertex,multiarrays,basevertex,unroll"
            )
        )
        val expected = mapOf(
            "multidrawOrderArrays" to "multiarrays,multiindirect,unroll",
            "multidrawOrderElements" to "multiarrays,indirect,multiindirect,multibasevertex,unroll",
            "multidrawOrderElementsBaseVertex" to
                    "compute,multibasevertex,indirect,multiindirect,basevertex,unroll",
            "multidrawOrderArraysIndirect" to "multiindirect,indirect",
            "multidrawOrderElementsIndirect" to "multiindirect,indirect"
        )
        expected.keys.forEach { store.putEnabled("renderer", it, true) }

        val config = resolveRendererConfig(
            rendererId = "renderer",
            spec = MobileGluesRenderer.configSpec,
            globalStore = store
        )

        expected.forEach { (id, order) ->
            assertEquals(ConfigScalar.StringValue(order), config.jsonFields[id])
        }
    }

    @Test
    fun enablingExceptionSavesCurrentExpandedOrder() {
        val store = MemoryRendererConfigStore()
        store.putValue(
            "renderer",
            "multidrawOrder",
            ConfigScalar.StringValue(
                "compute,native,indirect,multiindirect,multibasevertex,multiarrays,basevertex,unroll"
            )
        )
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val global = session.states.single { it.entry.id == "multidrawOrder" }
        val exception = session.states.single { it.entry.id == "multidrawOrderElementsBaseVertex" }
        val expected = ConfigScalar.StringValue(
            "compute,multibasevertex,indirect,multiindirect,basevertex,unroll"
        )

        assertEquals(expected, exception.value)
        exception.saveEnabled(true)
        assertNull(store.getValue("renderer", exception.entry.id))

        session.save()
        assertEquals(expected, store.getValue("renderer", exception.entry.id))

        global.saveValue(ConfigScalar.StringValue("unroll,native,compute"))
        session.save()
        assertEquals(global.value, store.getValue("renderer", global.entry.id))

        exception.reload()
        assertEquals(expected, exception.value)
    }

    @Test
    fun enablingExceptionStartsFromCurrentDefaultOrder() {
        val store = MemoryRendererConfigStore()
        val entry = globalEntry.copy(defaultEnabled = false)
        val session = RendererConfigSession("renderer", RendererConfigSpec(listOf(entry)), store, store)
        val state = session.states.single()
        val editedOrder = ConfigScalar.StringValue("compute,native")

        state.saveValue(editedOrder)
        state.saveEnabled(true)

        assertEquals(entry.defaultValue, state.value)
        session.save()
        assertEquals(entry.defaultValue, store.getValue("renderer", entry.id))
        assertEquals(true, store.getEnabled("renderer", entry.id))
    }

    @Test
    fun defaultGlobalOrderIsOmittedAndCustomOrderIsWritten() {
        val store = MemoryRendererConfigStore()
        val defaultConfig = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
        assertFalse(defaultConfig.jsonFields.containsKey("multidrawOrder"))

        store.putValue("renderer", "multidrawOrder", ConfigScalar.StringValue("compute,native"))
        val customConfig = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
        assertTrue(customConfig.jsonFields.containsKey("multidrawOrder"))
    }

    @Test
    fun disablingAndReenablingExceptionDiscardsOldIndependentOrder() {
        val store = MemoryRendererConfigStore()
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val global = session.states.single { it.entry.id == "multidrawOrder" }
        val exception = session.states.single { it.entry.id == "multidrawOrderElementsBaseVertex" }

        exception.saveEnabled(true)
        exception.saveValue(ConfigScalar.StringValue("unroll,compute"))
        session.save()
        exception.saveEnabled(false)
        session.save()
        assertNull(store.getValue("renderer", exception.entry.id))
        assertNull(store.getEnabled("renderer", exception.entry.id))

        global.saveValue(ConfigScalar.StringValue("compute,native"))
        session.save()
        exception.saveEnabled(true)
        assertEquals(
            "compute,multibasevertex,multiindirect,indirect,basevertex,unroll",
            exception.value.asString()
        )
    }

    @Test
    fun disablingAndReenablingWithoutSavingUsesCurrentGlobalExpansion() {
        val store = MemoryRendererConfigStore()
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val exception = session.states.single { it.entry.id == "multidrawOrderElementsBaseVertex" }
        val expected = exception.value

        exception.saveEnabled(true)
        exception.saveValue(ConfigScalar.StringValue("unroll,compute"))
        exception.saveEnabled(false)
        exception.saveEnabled(true)

        assertEquals(expected, exception.value)
        session.save()
        assertEquals(expected, store.getValue("renderer", exception.entry.id))
        assertEquals(true, store.getEnabled("renderer", exception.entry.id))
    }

    @Test
    fun resettingExceptionRestoresDefaultState() {
        val store = MemoryRendererConfigStore()
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val exception = session.states.single { it.entry.id == "multidrawOrderElementsBaseVertex" }
        val defaultValue = exception.value

        exception.saveEnabled(true)
        exception.saveValue(ConfigScalar.StringValue("unroll,compute"))
        exception.reset()

        assertEquals(defaultValue, exception.value)
        assertEquals(false, exception.enabled)
        assertNull(store.getValue("renderer", exception.entry.id))
        assertNull(store.getEnabled("renderer", exception.entry.id))
    }

    @Test
    fun resettingVersionExceptionFollowsGlobalConfiguration() {
        val globalStore = MemoryRendererConfigStore()
        val localStore = MemoryRendererConfigStore()
        val id = "multidrawOrderElementsBaseVertex"
        val globalValue = ConfigScalar.StringValue(
            "compute,multibasevertex,multiindirect,indirect,basevertex,unroll"
        )
        globalStore.putValue("renderer", id, globalValue)
        globalStore.putEnabled("renderer", id, true)
        localStore.putValue("renderer", id, ConfigScalar.StringValue("unroll"))
        localStore.putEnabled("renderer", id, false)
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, localStore, globalStore)
        val exception = session.states.single { it.entry.id == id }

        exception.reset()

        assertNull(localStore.getValue("renderer", id))
        assertNull(localStore.getEnabled("renderer", id))
        assertEquals(globalValue, exception.value)
        assertEquals(true, exception.enabled)
    }

    @Test
    fun defaultComparisonIncludesEnabledState() {
        val store = MemoryRendererConfigStore()
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val exception = session.states.single { it.entry.id == "multidrawOrderElementsBaseVertex" }

        assertTrue(exception.isUsingDefaultValue())
        exception.saveEnabled(true)
        assertFalse(exception.isUsingDefaultValue())
        exception.saveEnabled(false)
        assertTrue(exception.isUsingDefaultValue())
        exception.saveValue(ConfigScalar.StringValue("unroll,compute"))
        assertFalse(exception.isUsingDefaultValue())
    }

    @Test
    fun versionDefaultUsesInheritedGlobalValueAndEnabledState() {
        val globalStore = MemoryRendererConfigStore()
        val localStore = MemoryRendererConfigStore()
        val id = "multidrawOrderElementsBaseVertex"
        val globalValue = ConfigScalar.StringValue(
            "compute,multibasevertex,multiindirect,indirect,basevertex,unroll"
        )
        globalStore.putValue("renderer", id, globalValue)
        globalStore.putEnabled("renderer", id, true)
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, localStore, globalStore)
        val exception = session.states.single { it.entry.id == id }

        assertTrue(exception.isUsingDefaultValue())
        localStore.putValue("renderer", id, globalValue)
        localStore.putEnabled("renderer", id, true)
        exception.reload()
        assertTrue(exception.isUsingDefaultValue())

        exception.saveEnabled(false)
        assertFalse(exception.isUsingDefaultValue())
        exception.reset()
        assertTrue(exception.isUsingDefaultValue())
    }

    @Test
    fun mobileGluesNormalizesLegacyAndCustomValues() {
        val store = MemoryRendererConfigStore()
        store.putValue("renderer", "angleDepthClearFixMode", ConfigScalar.BooleanValue(true))
        val depthConfig = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
        assertEquals(ConfigScalar.IntValue(1), depthConfig.jsonFields["angleDepthClearFixMode"])

        listOf(0, -20).forEach { stored ->
            store.putValue("renderer", "maxGlslCacheSize", ConfigScalar.IntValue(stored))
            val config = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
            assertEquals(ConfigScalar.IntValue(-1), config.jsonFields["maxGlslCacheSize"])
        }
        store.putValue("renderer", "maxGlslCacheSize", ConfigScalar.StringValue(""))
        val emptyCacheConfig = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
        assertEquals(ConfigScalar.IntValue(-1), emptyCacheConfig.jsonFields["maxGlslCacheSize"])

        val expectedVersions = mapOf(
            47 to 46,
            38 to 33,
            31 to 32,
            -1 to 0,
            45 to 45
        )
        expectedVersions.forEach { (stored, expected) ->
            store.putValue("renderer", "customGLVersion", ConfigScalar.IntValue(stored))
            val config = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
            assertEquals(ConfigScalar.IntValue(expected), config.jsonFields["customGLVersion"])
        }
    }

    @Test
    fun mobileGluesToggleAndConfirmationSemantics() {
        val store = MemoryRendererConfigStore()
        store.putValue("renderer", "fsr1Setting", ConfigScalar.IntValue(3))
        val config = resolveRendererConfig("renderer", MobileGluesRenderer.configSpec, globalStore = store)
        assertEquals(ConfigScalar.IntValue(3), config.jsonFields["fsr1Setting"])
        val entries = MobileGluesRenderer.configSpec.entries.filterIsInstance<SingleChoiceEntry>().associateBy { it.id }
        assertTrue(entries.getValue("fsr1Setting").presentation is ChoicePresentation.Toggle)

        val glVersion = entries.getValue("customGLVersion")
        val confirmation = glVersion.confirmation!!
        assertEquals(41, confirmation.countdownSeconds)
        assertTrue(confirmation.html)
        assertTrue(
            confirmation.shouldConfirm(
                ConfigScalar.IntValue(0),
                ConfigScalar.IntValue(46),
                ConfigConfirmationContext()
            )
        )
        assertFalse(
            confirmation.shouldConfirm(
                ConfigScalar.IntValue(46),
                ConfigScalar.IntValue(45),
                ConfigConfirmationContext()
            )
        )

        val angleConfirmation = entries.getValue("enableANGLE").confirmation!!
        assertFalse(angleConfirmation.gpuRendererRequired(ConfigScalar.IntValue(1)))
        assertTrue(angleConfirmation.gpuRendererRequired(ConfigScalar.IntValue(3)))
        assertTrue(
            angleConfirmation.shouldConfirm(
                ConfigScalar.IntValue(1),
                ConfigScalar.IntValue(3),
                ConfigConfirmationContext("Adreno (TM) 740")
            )
        )
        assertFalse(
            angleConfirmation.shouldConfirm(
                ConfigScalar.IntValue(1),
                ConfigScalar.IntValue(3),
                ConfigConfirmationContext("Mali-G78")
            )
        )
    }

    @Test
    fun returningToStoredValueSkipsSave() {
        val store = MemoryRendererConfigStore()
        val storedValue = globalEntry.coerce(ConfigScalar.StringValue("unroll,compute"))
        store.putValue("renderer", globalEntry.id, storedValue)
        val session = RendererConfigSession("renderer", RendererConfigSpec(listOf(globalEntry)), store, store)
        val state = session.states.single()

        state.saveValue(ConfigScalar.StringValue("compute,native"))
        assertTrue(session.isModified())
        state.saveValue(storedValue)

        assertFalse(session.isModified())
        session.save()
        assertEquals(storedValue, store.getValue("renderer", globalEntry.id))
    }

    @Test
    fun returningToDefaultImmediatelyDisablesResetAvailability() {
        val store = MemoryRendererConfigStore()
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val state = session.states.single { it.entry.id == "sfpewLayer" }

        assertFalse(session.hasNonDefaultValues)
        state.saveValue(ConfigScalar.BooleanValue(false))
        assertTrue(session.hasNonDefaultValues)
        state.saveValue(ConfigScalar.BooleanValue(true))
        assertFalse(session.hasNonDefaultValues)

        session.save()
        assertNull(store.getValue("renderer", state.entry.id))
        assertNull(store.getEnabled("renderer", state.entry.id))
        assertFalse(session.isModified())
        assertFalse(session.hasNonDefaultValues)
    }

    @Test
    fun savingDefaultValueRemovesExistingGlobalOverride() {
        val store = MemoryRendererConfigStore()
        store.putValue("renderer", "sfpewLayer", ConfigScalar.BooleanValue(false))
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val state = session.states.single { it.entry.id == "sfpewLayer" }

        assertTrue(session.hasNonDefaultValues)
        state.saveValue(ConfigScalar.BooleanValue(true))
        assertFalse(session.hasNonDefaultValues)
        session.save()

        assertNull(store.getValue("renderer", state.entry.id))
        assertFalse(session.isModified())
    }

    @Test
    fun initializationPrunesDefaultEquivalentGlobalEntry() {
        val store = MemoryRendererConfigStore()
        val entry = globalEntry.copy(defaultEnabled = false)
        store.putValue("renderer", entry.id, entry.defaultValue)
        store.putEnabled("renderer", entry.id, false)

        val session = RendererConfigSession("renderer", RendererConfigSpec(listOf(entry)), store, store)

        assertFalse(session.hasNonDefaultValues)
        assertFalse(session.isModified())
        assertNull(store.getValue("renderer", entry.id))
        assertNull(store.getEnabled("renderer", entry.id))
    }

    @Test
    fun versionInitializationPrunesEntryMatchingGlobalValueAndEnabled() {
        val globalStore = MemoryRendererConfigStore()
        val localStore = MemoryRendererConfigStore()
        val entry = globalEntry.copy(defaultEnabled = false)
        val globalValue = entry.coerce(ConfigScalar.StringValue("compute,native"))
        globalStore.putValue("renderer", entry.id, globalValue)
        globalStore.putEnabled("renderer", entry.id, true)
        localStore.putValue("renderer", entry.id, globalValue)
        localStore.putEnabled("renderer", entry.id, true)

        val session = RendererConfigSession("renderer", RendererConfigSpec(listOf(entry)), localStore, globalStore)
        val state = session.states.single()

        assertNull(localStore.getValue("renderer", entry.id))
        assertNull(localStore.getEnabled("renderer", entry.id))
        assertEquals(globalValue, globalStore.getValue("renderer", entry.id))
        assertEquals(true, globalStore.getEnabled("renderer", entry.id))
        assertEquals(globalValue, state.value)
        assertEquals(true, state.enabled)
        assertFalse(session.hasNonDefaultValues)

        val newGlobalValue = entry.coerce(ConfigScalar.StringValue("unroll,compute"))
        globalStore.putValue("renderer", entry.id, newGlobalValue)
        globalStore.putEnabled("renderer", entry.id, false)
        state.reload()
        assertEquals(newGlobalValue, state.value)
        assertEquals(false, state.enabled)
        assertFalse(session.hasNonDefaultValues)
    }

    @Test
    fun versionEntryWithDifferentEnabledRemainsAnOverride() {
        val globalStore = MemoryRendererConfigStore()
        val localStore = MemoryRendererConfigStore()
        val entry = globalEntry.copy(defaultEnabled = false)
        val globalValue = entry.coerce(ConfigScalar.StringValue("compute,native"))
        globalStore.putValue("renderer", entry.id, globalValue)
        globalStore.putEnabled("renderer", entry.id, true)
        localStore.putValue("renderer", entry.id, globalValue)
        localStore.putEnabled("renderer", entry.id, false)

        val session = RendererConfigSession("renderer", RendererConfigSpec(listOf(entry)), localStore, globalStore)
        session.save()

        assertTrue(session.hasNonDefaultValues)
        assertEquals(globalValue, localStore.getValue("renderer", entry.id))
        assertEquals(false, localStore.getEnabled("renderer", entry.id))
    }

    @Test
    fun savingGlobalValueRemovesExistingVersionOverride() {
        val globalStore = MemoryRendererConfigStore()
        val localStore = MemoryRendererConfigStore()
        globalStore.putValue("renderer", "enableANGLE", ConfigScalar.IntValue(2))
        localStore.putValue("renderer", "enableANGLE", ConfigScalar.IntValue(0))
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, localStore, globalStore)
        val state = session.states.single { it.entry.id == "enableANGLE" }

        assertTrue(session.hasNonDefaultValues)
        state.saveValue(ConfigScalar.IntValue(2))
        assertFalse(session.hasNonDefaultValues)
        session.save()

        assertNull(localStore.getValue("renderer", state.entry.id))
        assertEquals(ConfigScalar.IntValue(2), globalStore.getValue("renderer", state.entry.id))
        assertEquals(ConfigScalar.IntValue(2), state.value)
    }

    @Test
    fun returningToGlobalValueDoesNotCreateVersionOverride() {
        val globalStore = MemoryRendererConfigStore()
        val localStore = MemoryRendererConfigStore()
        globalStore.putValue("renderer", "enableANGLE", ConfigScalar.IntValue(2))
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, localStore, globalStore)
        val state = session.states.single { it.entry.id == "enableANGLE" }

        assertFalse(session.hasNonDefaultValues)
        state.saveValue(ConfigScalar.IntValue(0))
        assertTrue(session.hasNonDefaultValues)
        state.saveValue(ConfigScalar.IntValue(2))
        assertFalse(session.hasNonDefaultValues)
        session.save()

        assertNull(localStore.getValue("renderer", state.entry.id))
        assertNull(localStore.getEnabled("renderer", state.entry.id))
        assertFalse(session.isModified())
    }

    @Test
    fun parentChangeKeepsInheritedChildrenAtDefault() {
        val store = MemoryRendererConfigStore()
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val parent = session.states.single { it.entry.id == "multidrawOrder" }
        val child = session.states.single { it.entry.id == "multidrawOrderElementsBaseVertex" }

        parent.saveValue(ConfigScalar.StringValue("compute,native"))

        assertTrue(child.isUsingDefaultValue())
        assertTrue(session.hasNonDefaultValues)
        session.save()
        assertNull(store.getValue("renderer", child.entry.id))
        assertNull(store.getEnabled("renderer", child.entry.id))
    }

    @Test
    fun parentChangeDoesNotOverwriteEnabledChildSnapshot() {
        val store = MemoryRendererConfigStore()
        val session = RendererConfigSession("renderer", MobileGluesRenderer.configSpec, store, store)
        val parent = session.states.single { it.entry.id == "multidrawOrder" }
        val child = session.states.single { it.entry.id == "multidrawOrderElementsBaseVertex" }

        child.saveEnabled(true)
        val snapshot = child.value
        parent.saveValue(ConfigScalar.StringValue("compute,native"))

        assertEquals(snapshot, child.value)
        assertFalse(child.isUsingDefaultValue())
        session.save()
        assertEquals(snapshot, store.getValue("renderer", child.entry.id))
    }

    @Test
    fun globalDefaultChangeInvalidatesDerivedDefaultState() {
        val globalStore = MemoryRendererConfigStore()
        val localStore = MemoryRendererConfigStore()
        val entry = globalEntry.copy(defaultEnabled = false)
        val localValue = entry.coerce(ConfigScalar.StringValue("compute,native"))
        globalStore.putValue("renderer", entry.id, entry.coerce(ConfigScalar.StringValue("unroll,compute")))
        localStore.putValue("renderer", entry.id, localValue)
        val session = RendererConfigSession("renderer", RendererConfigSpec(listOf(entry)), localStore, globalStore)
        val state = session.states.single()

        assertTrue(session.hasNonDefaultValues)
        globalStore.putValue("renderer", entry.id, localValue)
        state.reload()

        assertTrue(state.isUsingDefaultValue())
        assertFalse(session.hasNonDefaultValues)
    }

    @Test
    fun switchCoerceRecognizesFalseAndZeroWithoutBreakingCustomEnabledValues() {
        val entry = SwitchEntry(
            id = "switch",
            title = null,
            description = null,
            default = false,
            target = ConfigTarget.JsonField("switch")
        )

        assertFalse(entry.coerceBoolean(ConfigScalar.StringValue("")))
        assertFalse(entry.coerceBoolean(ConfigScalar.StringValue("false")))
        assertFalse(entry.coerceBoolean(ConfigScalar.StringValue("0")))
        assertFalse(entry.coerceBoolean(ConfigScalar.StringValue("0.0")))
        assertFalse(entry.coerceBoolean(ConfigScalar.IntValue(0)))
        assertFalse(entry.coerceBoolean(ConfigScalar.DoubleValue(0.0)))
        assertTrue(entry.coerceBoolean(ConfigScalar.StringValue("true")))
        assertTrue(entry.coerceBoolean(ConfigScalar.StringValue("custom")))
        assertTrue(entry.coerceBoolean(ConfigScalar.IntValue(2)))

        val zeroEnabled = entry.copy(enabledValue = ConfigScalar.StringValue("0"))
        assertTrue(zeroEnabled.coerceBoolean(ConfigScalar.StringValue("0")))
        assertTrue(zeroEnabled.coerceBoolean(ConfigScalar.IntValue(0)))
        val falseEnabled = entry.copy(enabledValue = ConfigScalar.StringValue("false"))
        assertTrue(falseEnabled.coerceBoolean(ConfigScalar.StringValue("false")))
    }

    private fun SwitchEntry.coerceBoolean(value: ConfigScalar): Boolean =
        (coerce(value) as ConfigScalar.BooleanValue).value

    private fun orderedEntry(vararg values: String) = OrderedChoiceEntry(
        id = "multidrawOrder",
        title = null,
        description = null,
        options = values.map { ChoiceOption(ConfigScalar.StringValue(it)) },
        defaultValue = ConfigScalar.StringValue(values.joinToString(",")),
        target = ConfigTarget.JsonField("multidrawOrder")
    )

    private class MemoryRendererConfigStore : RendererConfigStore {
        private val values = mutableMapOf<Pair<String, String>, ConfigScalar>()
        private val enabled = mutableMapOf<Pair<String, String>, Boolean>()

        override fun getValue(rendererId: String, entryId: String): ConfigScalar? =
            values[rendererId to entryId]

        override fun putValue(rendererId: String, entryId: String, value: ConfigScalar) {
            values[rendererId to entryId] = value
        }

        override fun getEnabled(rendererId: String, entryId: String): Boolean? =
            enabled[rendererId to entryId]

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
