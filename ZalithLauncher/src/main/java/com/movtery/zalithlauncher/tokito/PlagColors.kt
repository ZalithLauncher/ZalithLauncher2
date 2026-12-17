/*
 * Plag Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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

package com.movtery.zalithlauncher.tokito

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.movtery.zalithlauncher.setting.AllSettings
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** The three kinds of Plag Colors (the paid colors); [OFF] is the colors of the chosen theme */
enum class PlagColorMode(val id: Int) {
    OFF(0),
    RAINBOW(1),
    GRADIENT(2),
    GRAPHITE(3);

    companion object {
        fun of(id: Int): PlagColorMode = entries.firstOrNull { it.id == id } ?: OFF
    }
}

/**
 * What the Plag Colors say right now, as a plain value (so the theme can compare it and only repaints when it changes).
 *
 * @param a first color of the gradient (ARGB), [b] second, [c] third; only the Gradient mode uses them
 * @param angle direction of the gradient, in degrees
 * @param speed 0 = still, 1 = slow, 2 = normal, 3 = fast
 * @param accent the buttons, switches, sliders and highlights of the app take the colors
 * @param outline the cards get an outline of the gradient
 * @param surfaces the backgrounds of the app are painted too
 * @param shift degrees that the hue of the whole theme was turned (the "animate the whole theme" option)
 */
data class PlagPalette(
    val mode: PlagColorMode,
    val a: Int,
    val b: Int,
    val c: Int,
    val angle: Int,
    val speed: Int,
    val accent: Boolean,
    val outline: Boolean,
    val surfaces: Boolean,
    val shift: Int
)

/**
 * Plag Launcher: the Plag Colors. A paid extra ([TokiAuthLicense.PRICE_COLORS_BRL] real, one time) with three kinds of
 * colors that work in every theme of the launcher and that the player can change:
 *
 * - **Rainbow:** the colors of the rainbow;
 * - **Gradient:** a gradient of up to three colors chosen by the player (there are presets);
 * - **Graphite:** the cold gray of graphite, with a steel shine.
 *
 * How it paints, so it works on top of any theme (Liquid Glass, Neon, Minecraft, Transparent, any color theme):
 * 1. the **accent roles** of the Material color scheme (primary, secondary, tertiary and their containers) are
 *    replaced, so every button, switch, slider, chip and highlight of the launcher takes the colors, and the
 *    surfaces of the theme stay as they are (unless the player asks to paint them too);
 * 2. an **animated outline** is drawn on the cards (and other pieces that ask for it). It moves in the draw phase only,
 *    so nothing is composed again for every frame, and it stops by itself when the launcher is lightening itself
 *    for a recording or a live ([TokitoPerf.lightUi]).
 *
 * The colors only apply when they are unlocked ([owned]); before that the Themes page shows a preview.
 */
object PlagColors {
    private val ownedState = mutableStateOf(false)

    /** The Plag Colors are unlocked on this phone (a Plag Colors license, the admin license, or the free period) */
    val owned: Boolean get() = ownedState.value

    /**
     * Last day of the free period of the test version: the Plag Colors are free for everybody until Christmas of 2026
     * (this day included). After that day they need the license again. The date is the one of the phone.
     */
    val FREE_UNTIL: LocalDate = LocalDate.of(2026, 12, 25)

    /** The free period of the test version is running right now */
    fun freeNow(): Boolean = !LocalDate.now().isAfter(FREE_UNTIL)

    /** A license (Plag Colors or admin) unlocks the colors, whatever the free period says */
    fun licensed(): Boolean = runCatching { TokiAuthLicense.hasColors() }.getOrDefault(false)

    /** Reads the license and the date again. Called after every change of a license and when the theme starts. */
    fun refreshOwned() {
        ownedState.value = freeNow() || licensed()
    }

    // ---------------------------------------------------------------------------------------------------- palettes

    /** What the settings say, whether the colors are unlocked or not (the preview of the Themes page uses it) */
    @Composable
    fun settingsPalette(shift: Int = 0): PlagPalette {
        val mode = PlagColorMode.of(AllSettings.plagColorsMode.state).let { if (it == PlagColorMode.OFF) PlagColorMode.RAINBOW else it }
        //the player can keep the Rainbow still: then its colors do not move at all
        val still = mode == PlagColorMode.RAINBOW && !AllSettings.plagRainbowAnim.state
        return PlagPalette(
            mode = mode,
            a = AllSettings.plagColorA.state,
            b = AllSettings.plagColorB.state,
            c = AllSettings.plagColorC.state,
            angle = AllSettings.plagColorAngle.state,
            speed = if (still) 0 else AllSettings.plagColorSpeed.state,
            accent = AllSettings.plagColorAccent.state,
            outline = AllSettings.plagColorOutline.state,
            surfaces = AllSettings.plagColorSurfaces.state,
            shift = shift
        )
    }

    /**
     * The palette that the theme applies, or null when nothing is applied: the colors are not unlocked, or the mode is
     * off. With "animate the whole theme" on, [PlagPalette.shift] turns a little every few seconds.
     */
    @Composable
    fun activePalette(): PlagPalette? {
        val mode = PlagColorMode.of(AllSettings.plagColorsMode.state)
        val canApplyColors = owned && mode != PlagColorMode.OFF
        val animateHue = canApplyColors &&
            AllSettings.plagColorShift.state &&
            mode != PlagColorMode.GRAPHITE &&
            (mode != PlagColorMode.RAINBOW || AllSettings.plagRainbowAnim.state)
        val shift by produceState(0, animateHue) {
            if (!animateHue) {
                value = 0
                return@produceState
            }
            while (true) {
                delay(HUE_STEP_MS)
                //a short lag is being relieved: this step waits for the next one
                if (!TokitoPerf.lightUi()) value = (value + HUE_STEP_DEGREES) % 360
            }
        }
        if (!owned || mode == PlagColorMode.OFF) return null
        return settingsPalette(shift)
    }

    private const val HUE_STEP_MS = 5000L
    private const val HUE_STEP_DEGREES = 6

    // ---------------------------------------------------------------------------------------------------- the colors

    private val RAINBOW_STOPS = listOf(
        0xFFFF3B3B, 0xFFFF9F1C, 0xFFFFE62E, 0xFF3DDC84, 0xFF22D3EE, 0xFF4C6FFF, 0xFFB44CFF
    ).map { Color(it) }

    private val GRAPHITE_STOPS = listOf(
        0xFFE8ECF0, 0xFFA3AEBA, 0xFF5E6874, 0xFF343B43, 0xFF5E6874, 0xFFA3AEBA
    ).map { Color(it) }

    /**
     * The colors of the gradient, from the first back to the first (so the animated gradient has no seam).
     * Empty when the mode is off.
     */
    fun stops(p: PlagPalette): List<Color> {
        val list = when (p.mode) {
            PlagColorMode.RAINBOW -> RAINBOW_STOPS.map { shiftHue(it, p.shift) }
            PlagColorMode.GRADIENT -> listOf(Color(p.a), Color(p.b), Color(p.c)).map { shiftHue(it, p.shift) }
            PlagColorMode.GRAPHITE -> GRAPHITE_STOPS
            PlagColorMode.OFF -> return emptyList()
        }
        return list + list.first()
    }

    /**
     * The brush of the gradient for a piece of [size]: one full turn of the colors spans the piece along the
     * direction of the palette, and [phase] (0..1) slides it by one full turn, so the loop has no jump.
     */
    /** Black or white, whichever gives better contrast over the selected button gradient. */
    fun buttonContentColor(p: PlagPalette): Color {
        val colors = stops(p).dropLast(1)
        if (colors.isEmpty()) return Color.White
        val luminance = colors.map { it.luminance().toDouble() }.average()
        val blackContrast = (luminance + 0.05) / 0.05
        val whiteContrast = 1.05 / (luminance + 0.05)
        return if (blackContrast >= whiteContrast) Color.Black else Color.White
    }

    fun brush(p: PlagPalette, size: Size, phase: Float): Brush? {
        val colors = stops(p)
        if (colors.size < 2) return null
        val radians = Math.toRadians(p.angle.toDouble())
        val dx = cos(radians).toFloat()
        val dy = sin(radians).toFloat()
        val period = (abs(dx) * size.width + abs(dy) * size.height).coerceAtLeast(48f)
        val offset = phase * period
        val start = Offset(dx * offset, dy * offset)
        val end = Offset(start.x + dx * period, start.y + dy * period)
        return Brush.linearGradient(colors = colors, start = start, end = end, tileMode = TileMode.Repeated)
    }

    private fun shiftHue(color: Color, degrees: Int): Color {
        if (degrees % 360 == 0) return color
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        hsv[0] = (hsv[0] + degrees) % 360f
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    /** Black or white, whichever reads better over [color] */
    private fun on(color: Color): Color = if (color.luminance() > 0.5f) Color(0xFF101114) else Color.White

    /** The three accent colors (primary, secondary, tertiary) of a palette */
    private fun accents(p: PlagPalette, dark: Boolean): Triple<Color, Color, Color> = when (p.mode) {
        PlagColorMode.RAINBOW -> {
            val hue = (330 + p.shift).toFloat()
            Triple(
                Color.hsv(hue % 360f, 0.62f, 1f),
                Color.hsv((hue + 120f) % 360f, 0.62f, 1f),
                Color.hsv((hue + 240f) % 360f, 0.62f, 1f)
            )
        }
        PlagColorMode.GRADIENT -> Triple(
            shiftHue(Color(p.a), p.shift),
            shiftHue(Color(p.b), p.shift),
            shiftHue(Color(p.c), p.shift)
        )
        PlagColorMode.GRAPHITE -> if (dark) {
            Triple(Color(0xFFC9D1D9), Color(0xFF8FA3B8), Color(0xFF7FA6A6))
        } else {
            Triple(Color(0xFF3C444C), Color(0xFF56687A), Color(0xFF4B7373))
        }
        PlagColorMode.OFF -> Triple(Color.Unspecified, Color.Unspecified, Color.Unspecified)
    }

    /** A container of [color]: the surface of the theme with a good part of the color in it */
    private fun container(color: Color, base: ColorScheme, dark: Boolean): Color =
        lerp(base.surface, color, if (dark) 0.30f else 0.24f)

    /**
     * Puts the palette over the color scheme of the theme: the accent roles (when [PlagPalette.accent]) and the
     * surfaces (when [PlagPalette.surfaces]). Everything else of the theme is left as it is.
     */
    fun applyTo(p: PlagPalette, base: ColorScheme, dark: Boolean): ColorScheme {
        if (p.mode == PlagColorMode.OFF) return base
        var scheme = base
        val (primary, secondary, tertiary) = accents(p, dark)
        if (p.accent) {
            val primaryBox = container(primary, base, dark)
            val secondaryBox = container(secondary, base, dark)
            val tertiaryBox = container(tertiary, base, dark)
            scheme = scheme.copy(
                primary = primary,
                onPrimary = on(primary),
                primaryContainer = primaryBox,
                onPrimaryContainer = on(primaryBox),
                secondary = secondary,
                onSecondary = on(secondary),
                secondaryContainer = secondaryBox,
                onSecondaryContainer = on(secondaryBox),
                tertiary = tertiary,
                onTertiary = on(tertiary),
                tertiaryContainer = tertiaryBox,
                onTertiaryContainer = on(tertiaryBox),
                inversePrimary = lerp(primary, if (dark) Color.Black else Color.White, 0.35f),
                surfaceTint = primary
            )
        }
        if (p.surfaces) scheme = paintSurfaces(p, scheme, primary, dark)
        return scheme
    }

    private fun paintSurfaces(p: PlagPalette, base: ColorScheme, accent: Color, dark: Boolean): ColorScheme {
        if (p.mode == PlagColorMode.GRAPHITE) {
            return if (dark) {
                base.copy(
                    background = Color(0xFF15171A),
                    onBackground = Color(0xFFE6E8EB),
                    surface = Color(0xFF1A1D21),
                    onSurface = Color(0xFFE6E8EB),
                    surfaceVariant = Color(0xFF2B2F35),
                    onSurfaceVariant = Color(0xFFB5BBC2),
                    surfaceDim = Color(0xFF121417),
                    surfaceBright = Color(0xFF30343A),
                    surfaceContainerLowest = Color(0xFF101215),
                    surfaceContainerLow = Color(0xFF1B1E22),
                    surfaceContainer = Color(0xFF202328),
                    surfaceContainerHigh = Color(0xFF272A30),
                    surfaceContainerHighest = Color(0xFF2E3238),
                    outline = Color(0xFF7C848C),
                    outlineVariant = Color(0xFF3C4148)
                )
            } else {
                base.copy(
                    background = Color(0xFFF1F2F4),
                    onBackground = Color(0xFF1B1D21),
                    surface = Color(0xFFF6F7F8),
                    onSurface = Color(0xFF1B1D21),
                    surfaceVariant = Color(0xFFDDE0E4),
                    onSurfaceVariant = Color(0xFF454B52),
                    surfaceDim = Color(0xFFD9DCE0),
                    surfaceBright = Color(0xFFFAFAFB),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = Color(0xFFF0F1F3),
                    surfaceContainer = Color(0xFFE9EBEE),
                    surfaceContainerHigh = Color(0xFFE2E5E8),
                    surfaceContainerHighest = Color(0xFFDADDE1),
                    outline = Color(0xFF747B83),
                    outlineVariant = Color(0xFFC3C8CE)
                )
            }
        }
        //the other kinds: the surfaces of the theme with a little of the first color in them
        fun tint(color: Color, amount: Float) = lerp(color, accent, amount)
        return base.copy(
            background = tint(base.background, 0.06f),
            surface = tint(base.surface, 0.06f),
            surfaceVariant = tint(base.surfaceVariant, 0.10f),
            surfaceDim = tint(base.surfaceDim, 0.05f),
            surfaceBright = tint(base.surfaceBright, 0.12f),
            surfaceContainerLowest = tint(base.surfaceContainerLowest, 0.05f),
            surfaceContainerLow = tint(base.surfaceContainerLow, 0.07f),
            surfaceContainer = tint(base.surfaceContainer, 0.09f),
            surfaceContainerHigh = tint(base.surfaceContainerHigh, 0.11f),
            surfaceContainerHighest = tint(base.surfaceContainerHighest, 0.13f)
        )
    }

    // ------------------------------------------------------------------------------------------------- the presets

    /** A gradient of three colors that the player can pick with one tap */
    data class Preset(val nameRes: Int, val a: Int, val b: Int, val c: Int, val angle: Int)

    val presets: List<Preset> = listOf(
        Preset(com.movtery.zalithlauncher.R.string.plag_colors_preset_sunset, 0xFFFF5C8A.toInt(), 0xFFFF9F1C.toInt(), 0xFFFFE62E.toInt(), 45),
        Preset(com.movtery.zalithlauncher.R.string.plag_colors_preset_ocean, 0xFF00E5FF.toInt(), 0xFF4C6FFF.toInt(), 0xFF7C4DFF.toInt(), 60),
        Preset(com.movtery.zalithlauncher.R.string.plag_colors_preset_neon, 0xFFFF2BD6.toInt(), 0xFF7C4DFF.toInt(), 0xFF00E5FF.toInt(), 45),
        Preset(com.movtery.zalithlauncher.R.string.plag_colors_preset_forest, 0xFF3DDC84.toInt(), 0xFF00A86B.toInt(), 0xFFCCFF66.toInt(), 120),
        Preset(com.movtery.zalithlauncher.R.string.plag_colors_preset_candy, 0xFFFF8FD8.toInt(), 0xFFB388FF.toInt(), 0xFF80D8FF.toInt(), 30),
        Preset(com.movtery.zalithlauncher.R.string.plag_colors_preset_fire, 0xFFFF3B3B.toInt(), 0xFFFF7A00.toInt(), 0xFFFFD60A.toInt(), 90)
    )
}
