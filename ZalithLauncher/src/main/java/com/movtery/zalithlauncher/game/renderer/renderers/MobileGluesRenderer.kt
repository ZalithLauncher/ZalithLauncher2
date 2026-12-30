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

import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.renderer.ConfigurableRenderer
import com.movtery.zalithlauncher.game.renderer.config.ChoicePresentation
import com.movtery.zalithlauncher.game.renderer.config.ConfigConfirmation
import com.movtery.zalithlauncher.game.renderer.config.ConfigScalar
import com.movtery.zalithlauncher.game.renderer.config.ConfigTarget
import com.movtery.zalithlauncher.game.renderer.config.NumberSlider
import com.movtery.zalithlauncher.game.renderer.config.NumberSliderRange
import com.movtery.zalithlauncher.game.renderer.config.ResolvedRendererConfig
import com.movtery.zalithlauncher.game.renderer.config.rendererConfigSpec
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File

private const val TAG = "MobileGluesRenderer"

object MobileGluesRenderer : ConfigurableRenderer {
    override val configSpec = rendererConfigSpec {
        fixedEnv(
            "LIBGL_ES" to "3",
            "LIBGL_EGL" to "libmobileglues.so",
            "MG_COUNT_LAUNCH" to "1"
        )
        switch(
            id = "sfpewLayer",
            title = R.string.renderer_config_mg_sfpew_title,
            description = R.string.renderer_config_mg_sfpew_desc,
            default = true,
            target = ConfigTarget.SfpewLayer
        )
        choice(
            id = "enableANGLE",
            title = R.string.renderer_config_mg_angle_title,
            description = R.string.renderer_config_mg_angle_desc,
            default = 1,
            confirmation = ConfigConfirmation(
                message = R.string.renderer_config_mg_angle_adreno_warning,
                requiresGpuRenderer = true,
                gpuRendererRequired = { newValue -> newValue.intOrNull() == 3 },
                shouldConfirm = { _, newValue, context ->
                    val isAdreno740 = context.gpuRenderer.let {
                        it != null && it.contains("adreno", ignoreCase = true) && it.contains("740")
                    }
                    newValue.intOrNull() == 3 && isAdreno740
                }
            )
        ) {
            option(0, R.string.renderer_config_mg_angle_disable_when_possible)
            option(1, R.string.renderer_config_mg_angle_enable_when_possible)
            option(2, R.string.renderer_config_mg_angle_force_disable)
            option(3, R.string.renderer_config_mg_angle_force_enable)
        }
        choice(
            id = "enableNoError",
            title = R.string.renderer_config_mg_noerror_title,
            description = R.string.renderer_config_mg_noerror_desc,
            default = 0
        ) {
            option(0, R.string.renderer_config_mg_noerror_auto)
            option(1, R.string.renderer_config_mg_noerror_off)
            option(2, R.string.renderer_config_mg_noerror_shader)
            option(3, R.string.renderer_config_mg_noerror_framebuffer)
        }
        choice(
            id = "angleDepthClearFixMode",
            title = R.string.renderer_config_mg_depthfix_title,
            description = R.string.renderer_config_mg_depthfix_desc,
            default = 0,
            valueNormalizer = ::normalizeBooleanChoice,
            confirmation = ConfigConfirmation(
                message = R.string.renderer_config_mg_depthfix_warning,
                shouldConfirm = { _, newValue, _ -> newValue.intOrNull() == 1 }
            )
        ) {
            option(0, R.string.generic_disable)
            option(1, R.string.renderer_config_mg_depthfix_enable_1)
        }
        choice(
            id = "fsr1Setting",
            title = R.string.renderer_config_mg_fsr1_title,
            description = R.string.renderer_config_mg_fsr1_desc,
            default = 0,
            presentation = ChoicePresentation.Toggle(),
            confirmation = ConfigConfirmation(
                message = R.string.renderer_config_mg_fsr1_warning,
                shouldConfirm = { oldValue, newValue, _ ->
                    oldValue.intOrNull() == 0 && (newValue.intOrNull() ?: 0) > 0
                }
            )
        ) {
            option(0)
            option(1)
            option(2)
            option(3)
            option(4)
        }
        number(
            id = "maxGlslCacheSize",
            title = R.string.renderer_config_mg_glslcache_title,
            description = R.string.renderer_config_mg_glslcache_desc,
            defaultValue = ConfigScalar.IntValue(32),
            emptyValue = ConfigScalar.IntValue(-1),
            target = ConfigTarget.JsonField("maxGlslCacheSize"),
            slider = NumberSlider(
                range = MobileGluesGlslCacheRange,
                disabledText = R.string.generic_disable,
                suffix = "MiB"
            ),
            valueNormalizer = ::normalizeGlslCacheSize
        )
        switch(
            id = "enableExtComputeShader",
            title = R.string.renderer_config_mg_ext_compute_title,
            description = R.string.renderer_config_mg_ext_compute_desc,
            default = false,
            target = ConfigTarget.JsonField("enableExtComputeShader"),
            confirmation = ConfigConfirmation(
                message = R.string.renderer_config_mg_ext_compute_warning,
                shouldConfirm = { _, newValue, _ ->
                    (newValue as? ConfigScalar.BooleanValue)?.value == true
                }
            )
        )
        switch(
            id = "enableExtTimerQuery",
            title = R.string.renderer_config_mg_ext_timer_title,
            description = R.string.renderer_config_mg_ext_timer_desc,
            default = true,
            target = ConfigTarget.JsonField("enableExtTimerQuery"),
            inverted = true
        )
        switch(
            id = "enableExtDirectStateAccess",
            title = R.string.renderer_config_mg_ext_dsa_title,
            description = R.string.renderer_config_mg_ext_dsa_desc,
            default = false,
            target = ConfigTarget.JsonField("enableExtDirectStateAccess")
        )
        choice(
            id = "customGLVersion",
            title = R.string.renderer_config_mg_glversion_title,
            description = R.string.renderer_config_mg_glversion_desc,
            default = 0,
            valueNormalizer = ::normalizeGlVersion,
            confirmation = ConfigConfirmation(
                message = R.string.renderer_config_mg_glversion_warning,
                countdownSeconds = 41,
                html = true,
                shouldConfirm = { oldValue, newValue, _ ->
                    oldValue.intOrNull() == 0 && (newValue.intOrNull() ?: 0) != 0
                }
            )
        ) {
            option(0, R.string.generic_disable)
            option(46, "OpenGL 4.6")
            option(45, "OpenGL 4.5")
            option(44, "OpenGL 4.4")
            option(43, "OpenGL 4.3")
            option(42, "OpenGL 4.2")
            option(41, "OpenGL 4.1")
            option(40, "OpenGL 4.0")
            option(33, "OpenGL 3.3")
            option(32, "OpenGL 3.2")
        }
        orderedChoice(
            id = "multidrawOrder",
            title = R.string.renderer_config_mg_multidraw_order_title,
            description = R.string.renderer_config_mg_multidraw_order_desc,
            default = listOf(
                "native", "multiindirect", "multibasevertex", "multiarrays",
                "indirect", "basevertex", "unroll", "compute"
            ),
            target = ConfigTarget.JsonField("multidrawOrder", omitWhenDefault = true)
        ) {
            option(
                "native",
                R.string.renderer_config_mg_multidraw_native,
                R.string.renderer_config_mg_multidraw_native_desc
            )
            option("multiindirect", "MultiIndirect")
            option("multibasevertex", "MultiBaseVertex")
            option("multiarrays", "MultiArrays")
            option("indirect", "Indirect")
            option("basevertex", "BaseVertex")
            option("unroll", R.string.renderer_config_mg_multidraw_unroll)
            option("compute", R.string.renderer_config_mg_multidraw_compute)
        }
        orderedChoice(
            id = "multidrawOrderArrays",
            title = "glMultiDrawArrays",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf("multiarrays", "multiindirect", "unroll"),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multiarrays"
        ) {
            option("multiarrays", "MultiArrays")
            option("multiindirect", "MultiIndirect")
            option("unroll", R.string.renderer_config_mg_multidraw_unroll)
        }
        orderedChoice(
            id = "multidrawOrderElements",
            title = "glMultiDrawElements",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf("multiarrays", "multiindirect", "multibasevertex", "indirect", "unroll"),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multiarrays"
        ) {
            option("multiarrays", "MultiArrays")
            option("multiindirect", "MultiIndirect")
            option("multibasevertex", "MultiBaseVertex")
            option("indirect", "Indirect")
            option("unroll", R.string.renderer_config_mg_multidraw_unroll)
        }
        orderedChoice(
            id = "multidrawOrderElementsBaseVertex",
            title = "glMultiDrawElementsBaseVertex",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf(
                "multibasevertex", "multiindirect", "indirect", "basevertex", "unroll", "compute"
            ),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multibasevertex"
        ) {
            option("multibasevertex", "MultiBaseVertex")
            option("multiindirect", "MultiIndirect")
            option("indirect", "Indirect")
            option("basevertex", "BaseVertex")
            option("unroll", R.string.renderer_config_mg_multidraw_unroll)
            option("compute", R.string.renderer_config_mg_multidraw_compute)
        }
        orderedChoice(
            id = "multidrawOrderArraysIndirect",
            title = "glMultiDrawArraysIndirect",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf("multiindirect", "indirect"),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multiindirect"
        ) {
            option("multiindirect", "MultiIndirect")
            option("indirect", "Indirect")
        }
        orderedChoice(
            id = "multidrawOrderElementsIndirect",
            title = "glMultiDrawElementsIndirect",
            description = R.string.renderer_config_mg_multidraw_exception_desc,
            default = listOf("multiindirect", "indirect"),
            defaultEnabled = false,
            inheritFrom = "multidrawOrder",
            nativeValue = "multiindirect"
        ) {
            option("multiindirect", "MultiIndirect")
            option("indirect", "Indirect")
        }
    }

    override val legacyConfigKeys: List<String> = listOf("builtin:mobileglues")

    override fun getRendererId(): String = "opengles3_mobileglues"

    override fun getUniqueIdentifier(): String = "acaf8100-bbaf-4d68-b30d-38bf42fcd640"

    override fun supportsSfpewByDefault(): Boolean = true

    override fun getRendererName(): String = "MobileGlues"

    override fun getRendererSummary(): String = "OpenGL 4.0"

    override fun getMinMCVersion(config: ResolvedRendererConfig?): String? =
        // 关闭 SFPEW 兼容层后，1.17 之前的版本无法获得 FPE 支持
        if (config?.sfpewLayerEnabled == false) "1.17" else null

    override fun getConfiguredEnv(config: ResolvedRendererConfig): Map<String, String> {
        val mgDir = File(PathManager.DIR_FILES_PRIVATE, "mobileglues")
        val result = MobileGluesConfigWriter.write(mgDir, config.jsonFields)
        if (result is MobileGluesWriteResult.Failed) {
            Logger.warning(TAG, "Failed to write the MobileGlues configuration.", result.error)
        }
        return config.environment + ("MG_DIR_PATH" to mgDir.absolutePath)
    }

    override fun getDlopenLibrary(): Lazy<List<String>> = lazy { emptyList() }

    override fun getRendererLibrary(): String = "libmobileglues.so"

    override fun getRendererEGL(): String = "libmobileglues.so"
}

private fun ConfigScalar.intOrNull(): Int? = when (this) {
    is ConfigScalar.StringValue -> value.trim().toIntOrNull()
    is ConfigScalar.BooleanValue -> if (value) 1 else 0
    is ConfigScalar.IntValue -> value
    is ConfigScalar.DoubleValue -> null
}

private fun normalizeBooleanChoice(value: ConfigScalar): ConfigScalar = when (value) {
    is ConfigScalar.BooleanValue -> ConfigScalar.IntValue(if (value.value) 1 else 0)
    is ConfigScalar.StringValue -> when (value.value.trim().lowercase()) {
        "true" -> ConfigScalar.IntValue(1)
        "false" -> ConfigScalar.IntValue(0)
        else -> value
    }
    else -> value
}

private fun normalizeGlslCacheSize(value: ConfigScalar): ConfigScalar {
    if (value is ConfigScalar.StringValue && value.value.isEmpty()) return value
    val wire = value.intOrNull() ?: return value
    return ConfigScalar.IntValue(if (wire > 0) wire else -1)
}

private fun normalizeGlVersion(value: ConfigScalar): ConfigScalar {
    val wire = value.intOrNull() ?: return ConfigScalar.IntValue(0)
    val normalized = when {
        wire == 0 || wire == 32 || wire == 33 || wire in 40..46 -> wire
        wire > 46 -> 46
        wire in 34..39 -> 33
        wire in 1..31 -> 32
        else -> 0
    }
    return ConfigScalar.IntValue(normalized)
}

/** GLSL 缓存滑块的 MiB 取值范围 */
internal object MobileGluesGlslCacheRange : NumberSliderRange {
    private const val RAM_DIVISOR = 16L
    private const val MIN_UPPER_BOUND_MIB = 64L
    private const val MAX_UPPER_BOUND_MIB = 8192L

    fun baseCeiling(totalRamBytes: Long): Int =
        (totalRamBytes / (RAM_DIVISOR * 1024 * 1024))
            .coerceIn(MIN_UPPER_BOUND_MIB, MAX_UPPER_BOUND_MIB)
            .toInt()

    override fun range(currentValue: Int, totalRamBytes: Long): IntRange =
        -1..maxOf(baseCeiling(totalRamBytes), currentValue)
}
