package com.movtery.zalithlauncher.game.renderer

object RendererEnvironment {
    fun configure(env: MutableMap<String, String>, plugin: Boolean) {
        val id = when (val raw = env["POJAV_RENDERER"] ?: return) {
            "opengles3_desktopgl_zink_kopper" -> "mesa_gallium_zink"
            "vulkan_zink" -> "osmesa_gallium_zink"
            "gallium_virgl" -> "osmesa_gallium_virgl"
            "gallium_freedreno" -> "osmesa_gallium_freedreno"
            "gallium_panfrost" -> "osmesa_gallium_panfrost"
            "custom_gallium", "osmesa_gallium_custom" -> "osmesa_custom"
            "mesa_gallium_custom" -> "mesa_custom"
            else -> raw
        }
        val mesa = id == "mesa_custom" || id.startsWith("mesa_gallium_")
        val osmesa = id == "osmesa_custom" || id.startsWith("osmesa_gallium_")
        if (!mesa && !osmesa) {
            env["POJAV_RENDERER"] = id
            return
        }
        val driver = if (plugin || id == "mesa_custom" || id == "osmesa_custom") {
            env["GALLIUM_DRIVER_PLUGIN"]?.takeIf { it.isNotBlank() }
                ?: id.takeIf { it != "mesa_custom" && it != "osmesa_custom" }?.substringAfter("gallium_")
                ?: env["GALLIUM_DRIVER"]?.takeIf { it.isNotBlank() }
        } else id.substringAfter("gallium_")
        requireNotNull(driver) { "$id requires GALLIUM_DRIVER_PLUGIN" }
        env["POJAV_RENDERER"] = if (plugin) {
            if (mesa) "mesa_custom" else "osmesa_custom"
        } else id
        if (plugin || id.endsWith("_custom")) env["GALLIUM_DRIVER_PLUGIN"] = driver
        env["GALLIUM_DRIVER"] = if (driver == "virgl") "virpipe" else driver
        if (osmesa && driver == "panfrost") env.putIfAbsent("MESA_DISK_CACHE_SINGLE_FILE", "1")
        if (mesa) {
            env.putIfAbsent("MESA_LOADER_DRIVER_OVERRIDE", when (driver) {
                "freedreno" -> "kgsl"
                "virgl", "virpipe" -> "virpipe"
                else -> driver
            })
            env.putIfAbsent("allow_higher_compat_version", "true")
            env.putIfAbsent("allow_glsl_extension_directive_midshader", "true")
            env.putIfAbsent("LIBGL_ES", "3")
            if (driver == "virgl" || driver == "virpipe") {
                env.putIfAbsent("LIBGL_ALWAYS_SOFTWARE", "true")
                env.putIfAbsent("SWRAST_NO_PRESENT", "true")
                env.putIfAbsent("MESA_GL_VERSION_OVERRIDE", "4.3")
                env.putIfAbsent("MESA_GLSL_VERSION_OVERRIDE", "430")
            } else if (driver == "zink" || driver == "freedreno") {
                env.putIfAbsent("MESA_GL_VERSION_OVERRIDE", "4.6")
                env.putIfAbsent("MESA_GLSL_VERSION_OVERRIDE", "460")
            }
        }
    }
}
