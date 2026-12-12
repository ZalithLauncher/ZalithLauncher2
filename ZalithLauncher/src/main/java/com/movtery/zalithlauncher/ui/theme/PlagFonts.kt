/*
 * Plag Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Plag Launcher contributors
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

package com.movtery.zalithlauncher.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Plag Launcher: the font of the whole launcher (`AllSettings.launcherFont`).
 *
 * - [LAUNCHER]: the own look of the launcher, as it always was. With the Minecraft layout on, the Minecraft font comes by itself.
 * - [SYSTEM]: the font of the phone.
 * - [SANS]: plain sans-serif letters.
 * - [MINECRAFT]: blocky letters like the game (Monocraft, SIL Open Font License, see docs/licenses).
 * - [LILITA]: Lilita One, round and bold letters (SIL Open Font License, see docs/licenses).
 * - `custom:<file name>`: a font that the player imported (.ttf or .otf), kept in the `fonts` folder of the app.
 *
 * The font is put in the typography of the theme ([typography]), so it reaches every text that uses the styles of the theme.
 */
object PlagFonts {
    const val LAUNCHER = "launcher"
    const val SYSTEM = "system"
    const val SANS = "sans"
    const val MINECRAFT = "minecraft"
    const val LILITA = "lilita"
    const val CUSTOM_PREFIX = "custom:"

    private const val TAG = "PlagFonts"

    /** A font file is small (the biggest ones have a few MB); more than this is not a font that a launcher needs */
    private const val MAX_BYTES = 20L * 1024 * 1024

    /** The file is bigger than [MAX_BYTES] */
    class TooBigException : Exception("The font file is too big")

    val minecraftFamily: FontFamily by lazy { FontFamily(Font(R.font.monocraft)) }
    val lilitaFamily: FontFamily by lazy { FontFamily(Font(R.font.lilita_one_regular)) }

    private val customCache = ConcurrentHashMap<String, FontFamily>()

    fun fontsDir(context: Context): File = File(context.filesDir, "fonts")

    /** What is used: with the Minecraft layout on, the own look of the launcher is the Minecraft font */
    fun effectiveChoice(choice: String, style: LauncherStyle): String =
        if (choice == LAUNCHER && style == LauncherStyle.MINECRAFT) MINECRAFT else choice

    /** The family of a choice, or null for "keep the typography of the launcher as it is" */
    fun familyOf(context: Context, choice: String): FontFamily? = when {
        choice == SYSTEM -> FontFamily.Default
        choice == SANS -> FontFamily.SansSerif
        choice == MINECRAFT -> minecraftFamily
        choice == LILITA -> lilitaFamily
        choice.startsWith(CUSTOM_PREFIX) -> customFamily(context, choice.removePrefix(CUSTOM_PREFIX))
        else -> null
    }

    /** The Minecraft font has ligatures made for code (-> and ==): they are turned off for normal text */
    fun featuresOf(choice: String): String? = if (choice == MINECRAFT) "liga 0, calt 0" else null

    private fun customFamily(context: Context, name: String): FontFamily? {
        val dir = fontsDir(context)
        val file = File(dir, name)
        //the name comes from a setting: it never leaves the folder of the fonts
        if (!file.isFile || file.parentFile?.canonicalPath != dir.canonicalPath) return null
        val key = file.absolutePath + ":" + file.lastModified()
        customCache[key]?.let { return it }
        val family = runCatching { Typeface.Builder(file).build()?.let { FontFamily(it) } }
            .onFailure { Logger.warning(TAG, "Could not load the font ${file.name}", it) }
            .getOrNull()
        if (family != null) customCache[key] = family
        return family
    }

    /** The typography of the launcher with the chosen font in every style (the base typography itself for "launcher") */
    fun typography(base: Typography, context: Context, choice: String, style: LauncherStyle): Typography {
        val effective = effectiveChoice(choice, style)
        val family = familyOf(context, effective) ?: return base
        val features = featuresOf(effective)
        fun TextStyle.styled(): TextStyle =
            if (features != null) copy(fontFamily = family, fontFeatureSettings = features) else copy(fontFamily = family)
        return base.copy(
            displayLarge = base.displayLarge.styled(),
            displayMedium = base.displayMedium.styled(),
            displaySmall = base.displaySmall.styled(),
            headlineLarge = base.headlineLarge.styled(),
            headlineMedium = base.headlineMedium.styled(),
            headlineSmall = base.headlineSmall.styled(),
            titleLarge = base.titleLarge.styled(),
            titleMedium = base.titleMedium.styled(),
            titleSmall = base.titleSmall.styled(),
            bodyLarge = base.bodyLarge.styled(),
            bodyMedium = base.bodyMedium.styled(),
            bodySmall = base.bodySmall.styled(),
            labelLarge = base.labelLarge.styled(),
            labelMedium = base.labelMedium.styled(),
            labelSmall = base.labelSmall.styled()
        )
    }

    /** The fonts that the player imported, by name */
    fun imported(context: Context): List<File> {
        val files = fontsDir(context).listFiles { file ->
            file.isFile && !file.name.startsWith(".") &&
                    (file.extension.equals("ttf", ignoreCase = true) || file.extension.equals("otf", ignoreCase = true))
        }
        return files?.sortedBy { it.name.lowercase() } ?: emptyList()
    }

    /**
     * Copies a font that the player picked into the folder of the fonts. A file that Android cannot read as a font, or
     * that is too big ([TooBigException]), never gets in. Call it away from the main thread.
     */
    fun import(context: Context, uri: Uri): Result<File> = runCatching {
        val dir = fontsDir(context)
        dir.mkdirs()
        val shown = context.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
            ?: uri.lastPathSegment
            ?: "font.ttf"
        val extension = if (shown.endsWith(".otf", ignoreCase = true)) "otf" else "ttf"
        val stem = shown.substringBeforeLast('.', shown)
            .replace(Regex("[^A-Za-z0-9 _.-]"), "_")
            .trim()
            .take(48)
            .ifBlank { "font" }

        val temp = File(dir, ".import.tmp")
        try {
            var total = 0L
            val input = context.contentResolver.openInputStream(uri) ?: throw IllegalStateException("Cannot open the file")
            input.use { source ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = source.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_BYTES) throw TooBigException()
                        output.write(buffer, 0, read)
                    }
                }
            }
            Typeface.Builder(temp).build() ?: throw IllegalArgumentException("Not a font")
            var target = File(dir, "$stem.$extension")
            var number = 2
            while (target.exists()) {
                target = File(dir, "$stem ($number).$extension")
                number++
            }
            if (!temp.renameTo(target)) throw IllegalStateException("Cannot save the font")
            target
        } finally {
            temp.delete()
        }
    }.onFailure { Logger.warning(TAG, "Could not import the font", it) }

    /** Removes an imported font; if it was the chosen one the launcher goes back to its own look */
    fun delete(file: File) {
        if (AllSettings.launcherFont.getValue() == CUSTOM_PREFIX + file.name) {
            AllSettings.launcherFont.save(LAUNCHER)
        }
        file.delete()
    }
}
