package com.movtery.zalithlauncher.game.renderer

import org.junit.Assert.*
import org.junit.Test

class RendererEnvironmentTest {
    private fun configure(id: String, plugin: Boolean = false, vararg values: Pair<String, String>) =
        mutableMapOf("POJAV_RENDERER" to id, *values).also {
            RendererEnvironment.configure(it, plugin)
        }

    @Test
    fun builtinsSelectEglDriverAndVersion() {
        for ((driver, loader) in listOf("zink" to "zink", "freedreno" to "kgsl")) {
            val env = configure("mesa_gallium_$driver")
            assertEquals("mesa_gallium_$driver", env["POJAV_RENDERER"])
            assertEquals(driver, env["GALLIUM_DRIVER"])
            assertEquals(loader, env["MESA_LOADER_DRIVER_OVERRIDE"])
            assertEquals("4.6", env["MESA_GL_VERSION_OVERRIDE"])
            assertEquals("460", env["MESA_GLSL_VERSION_OVERRIDE"])
            assertFalse(env.containsKey("GALLIUM_DRIVER_PLUGIN"))
        }
        val virgl = configure("mesa_gallium_virgl")
        assertEquals("virpipe", virgl["GALLIUM_DRIVER"])
        assertEquals("virpipe", virgl["MESA_LOADER_DRIVER_OVERRIDE"])
        assertEquals("true", virgl["LIBGL_ALWAYS_SOFTWARE"])
        assertEquals("true", virgl["SWRAST_NO_PRESENT"])
        assertEquals("4.3", virgl["MESA_GL_VERSION_OVERRIDE"])
        assertEquals("430", virgl["MESA_GLSL_VERSION_OVERRIDE"])
    }

    @Test
    fun pluginSelectionTakesPriorityAndPreservesExplicitSettings() {
        val env = configure("mesa_gallium_zink", true,
            "GALLIUM_DRIVER_PLUGIN" to "freedreno",
            "MESA_GL_VERSION_OVERRIDE" to "4.5",
            "MESA_GLSL_VERSION_OVERRIDE" to "450",
            "MESA_LOADER_DRIVER_OVERRIDE" to "msm")
        assertEquals("mesa_custom", env["POJAV_RENDERER"])
        assertEquals("freedreno", env["GALLIUM_DRIVER"])
        assertEquals("4.5", env["MESA_GL_VERSION_OVERRIDE"])
        assertEquals("450", env["MESA_GLSL_VERSION_OVERRIDE"])
        assertEquals("msm", env["MESA_LOADER_DRIVER_OVERRIDE"])
    }

    @Test
    fun legacyPluginsKeepOsmesaAndInferTheirDriver() {
        for (driver in listOf("zink", "virgl", "freedreno", "panfrost")) {
            val id = if (driver == "zink") "vulkan_zink" else "gallium_$driver"
            val env = configure(id, true)
            assertEquals("osmesa_custom", env["POJAV_RENDERER"])
            assertEquals(driver, env["GALLIUM_DRIVER_PLUGIN"])
            assertFalse(env.containsKey("SWRAST_NO_PRESENT"))
            assertFalse(env.containsKey("MESA_GL_VERSION_OVERRIDE"))
        }
        assertEquals("mesa_custom", configure("opengles3_desktopgl_zink_kopper", true)["POJAV_RENDERER"])
    }

    @Test
    fun customPluginAcceptsGalliumDriverAndVirpipeAlias() {
        val env = configure("mesa_custom", true, "GALLIUM_DRIVER" to "virpipe")
        assertEquals("virpipe", env["GALLIUM_DRIVER_PLUGIN"])
        assertEquals("virpipe", env["MESA_LOADER_DRIVER_OVERRIDE"])
        assertEquals("430", env["MESA_GLSL_VERSION_OVERRIDE"])
        val osm = configure("osmesa_custom", true, "GALLIUM_DRIVER_PLUGIN" to "zink")
        assertEquals("zink", osm["GALLIUM_DRIVER"])
        assertFalse(osm.containsKey("MESA_LOADER_DRIVER_OVERRIDE"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun customPluginRequiresDriver() {
        configure("mesa_custom", true)
    }

    @Test
    fun unrelatedRenderersKeepTheirEnvironment() {
        val env = mutableMapOf("POJAV_RENDERER" to "opengles2", "LIBGL_ES" to "2")
        val original = env.toMap()
        RendererEnvironment.configure(env, true)
        assertEquals(original, env)
    }
}
