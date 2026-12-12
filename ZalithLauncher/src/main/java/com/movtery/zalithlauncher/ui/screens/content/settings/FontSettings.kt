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

package com.movtery.zalithlauncher.ui.screens.content.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.theme.PlagFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class FontOption(
    val id: String,
    @StringRes val label: Int,
    @StringRes val hint: Int
)

private val fontOptions = listOf(
    FontOption(PlagFonts.SYSTEM, R.string.plag_font_system, R.string.plag_font_system_hint),
    FontOption(PlagFonts.LAUNCHER, R.string.plag_font_launcher, R.string.plag_font_launcher_hint),
    FontOption(PlagFonts.SANS, R.string.plag_font_sans, R.string.plag_font_sans_hint),
    FontOption(PlagFonts.MINECRAFT, R.string.plag_font_minecraft, R.string.plag_font_minecraft_hint),
    FontOption(PlagFonts.LILITA, R.string.plag_font_lilita, R.string.plag_font_lilita_hint)
)

/**
 * Plag Launcher: the font of the launcher. The list shows every font written in its own letters; the last part lets the
 * player import a .ttf or .otf from the phone, and the imported fonts go in the list too (with a button to remove them).
 */
@Composable
fun FontSettingsContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = AllSettings.launcherFont.state
    var imported by remember { mutableStateOf(PlagFonts.imported(context)) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) { PlagFonts.import(context, uri) }
                result
                    .onSuccess { file ->
                        imported = PlagFonts.imported(context)
                        errorRes = null
                        AllSettings.launcherFont.save(PlagFonts.CUSTOM_PREFIX + file.name)
                    }
                    .onFailure { error ->
                        errorRes = if (error is PlagFonts.TooBigException) R.string.plag_font_error_big
                        else R.string.plag_font_error
                    }
            }
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.plag_font_title),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = stringResource(R.string.plag_font_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))

        fontOptions.forEach { option ->
            FontRow(
                selected = current == option.id,
                label = stringResource(option.label),
                hint = stringResource(option.hint),
                family = when (option.id) {
                    PlagFonts.SYSTEM -> FontFamily.Default
                    PlagFonts.SANS -> FontFamily.SansSerif
                    PlagFonts.MINECRAFT -> PlagFonts.minecraftFamily
                    PlagFonts.LILITA -> PlagFonts.lilitaFamily
                    else -> null
                },
                features = PlagFonts.featuresOf(option.id),
                onClick = { AllSettings.launcherFont.save(option.id) }
            )
        }

        imported.forEach { file ->
            val id = PlagFonts.CUSTOM_PREFIX + file.name
            FontRow(
                selected = current == id,
                label = file.nameWithoutExtension,
                hint = null,
                family = PlagFonts.familyOf(context, id),
                features = null,
                onClick = { AllSettings.launcherFont.save(id) },
                trailing = {
                    TextButton(
                        onClick = {
                            PlagFonts.delete(file)
                            imported = PlagFonts.imported(context)
                        }
                    ) {
                        Text(stringResource(R.string.plag_font_delete))
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        FilledTonalButton(onClick = { picker.launch(arrayOf("*/*")) }) {
            Text(stringResource(R.string.plag_font_import))
        }
        Text(
            text = stringResource(R.string.plag_font_import_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        errorRes?.let { res ->
            Text(
                text = stringResource(res),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun FontRow(
    selected: Boolean,
    label: String,
    hint: String?,
    family: FontFamily?,
    features: String?,
    onClick: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    val base = MaterialTheme.typography.titleSmall
    val labelStyle = if (family != null) base.copy(fontFamily = family, fontFeatureSettings = features) else base
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = labelStyle)
            if (hint != null) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        trailing?.invoke()
    }
}
