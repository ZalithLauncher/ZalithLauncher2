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

package com.movtery.zalithlauncher.ui.components

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.movtery.zalithlauncher.ui.components.NeonSlider as Slider
import com.movtery.zalithlauncher.ui.components.NeonSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.colorpicker.rememberColorPickerController
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.PlagColorMode
import com.movtery.zalithlauncher.tokito.PlagColors
import com.movtery.zalithlauncher.tokito.PlagPalette
import com.movtery.zalithlauncher.tokito.TokiAuthLicense
import com.movtery.zalithlauncher.tokito.TokitoLinks
import com.movtery.zalithlauncher.ui.theme.plagGradientFill
import com.movtery.zalithlauncher.ui.theme.rememberPlagPhase
import kotlin.math.roundToInt

/**
 * Plag Launcher: the Plag Colors page (rainbow, gradient and graphite), the paid extra of R$ 1 that works in every
 * theme of the launcher. It is used by the Themes page and by the launcher settings.
 *
 * - The tiles are live previews of each kind (they move), free to look at before buying.
 * - Everything can be customized: the three colors of the gradient (the picker, or one of the presets), its direction,
 *   its speed, and what it paints (the buttons and highlights, the outline of the cards, the backgrounds, the hue of
 *   the whole theme).
 * - Before the purchase the choices are saved, but the app does not use them yet. The purchase is made on the shop of
 *   the Tokito (the same as the TokiAuth Original): the shop signs a license and brings the player back to the
 *   launcher, which checks the signature on the phone ([TokiAuthLicense.activateFromLink]).
 */
@Composable
fun PlagColorsContent(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    val licenseChanges by TokiAuthLicense.changes.collectAsStateWithLifecycle()
    val owned = PlagColors.owned
    val info = remember(licenseChanges, owned) { TokiAuthLicense.colorsInfo() }
    val licensed = remember(licenseChanges, owned) { PlagColors.licensed() }
    //open only because of the free period of the test version (no license at all)
    val viaFree = owned && !licensed
    val viaAdmin = licensed && info == null

    val saved = PlagColors.settingsPalette()
    //one animation for the three tiles (it stays still while the launcher lightens itself for a recording)
    val phase = rememberPlagPhase(saved)
    val scheme = MaterialTheme.colorScheme

    var editing by remember { mutableIntStateOf(-1) }
    var keyDialog by remember { mutableStateOf(false) }
    var shopFailed by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.plag_colors_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.plag_colors_summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Text(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (owned) scheme.tertiaryContainer else scheme.secondaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                text = when {
                    viaFree -> stringResource(R.string.plag_colors_badge_free)
                    viaAdmin -> stringResource(R.string.plag_colors_badge_admin)
                    owned -> stringResource(R.string.plag_colors_badge_owned)
                    else -> stringResource(R.string.plag_colors_badge_price, TokiAuthLicense.PRICE_COLORS_BRL)
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (owned) scheme.onTertiaryContainer else scheme.onSecondaryContainer
            )
        }

        //the three available choices; each one is a live preview
        val centers = remember { mutableMapOf<PlagColorMode, Offset>() }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(PlagColorMode.RAINBOW, PlagColorMode.GRADIENT, PlagColorMode.GRAPHITE).forEach { mode ->
                ModeTile(
                    modifier = Modifier
                        .weight(1f)
                        .onGloballyPositioned { centers[mode] = it.boundsInWindow().center },
                    mode = mode,
                    palette = saved,
                    phase = phase,
                    selected = saved.mode == mode,
                    onClick = {
                        AllSettings.plagColorsMode.save(mode.id)
                        //a trail of flames in the chosen colors spreads from the tile (the colors of the theme have none)
                        if (mode != PlagColorMode.OFF) {
                            PlagFlame.fire(PlagColors.stops(saved.copy(mode = mode)), centers[mode])
                        }
                    }
                )
            }
        }
        if (!owned && saved.mode != PlagColorMode.OFF) {
            Text(
                text = stringResource(R.string.plag_colors_preview_note),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }

        if (saved.mode == PlagColorMode.GRADIENT) {
            Text(
                text = stringResource(R.string.plag_colors_gradient_colors),
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(saved.a, saved.b, saved.c).forEachIndexed { index, argb ->
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(2.dp, scheme.outline, CircleShape)
                            .clickable { editing = index }
                    )
                }
            }
            Text(
                text = stringResource(R.string.plag_colors_presets),
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlagColors.presets.forEach { preset ->
                    FilterChip(
                        selected = saved.a == preset.a && saved.b == preset.b && saved.c == preset.c,
                        onClick = {
                            AllSettings.plagColorA.save(preset.a)
                            AllSettings.plagColorB.save(preset.b)
                            AllSettings.plagColorC.save(preset.c)
                            AllSettings.plagColorAngle.save(preset.angle)
                            PlagFlame.fire(
                                listOf(Color(preset.a), Color(preset.b), Color(preset.c), Color(preset.a)),
                                null
                            )
                        },
                        label = { Text(stringResource(preset.nameRes)) }
                    )
                }
            }
        }

        if (saved.mode != PlagColorMode.OFF) {
            Text(
                text = stringResource(R.string.plag_colors_angle, saved.angle),
                style = MaterialTheme.typography.labelLarge
            )
            Slider(
                value = saved.angle.toFloat(),
                onValueChange = { AllSettings.plagColorAngle.updateState(it.roundToInt()) },
                onValueChangeFinished = { AllSettings.plagColorAngle.save() },
                valueRange = 0f..360f
            )
            Text(
                text = stringResource(R.string.plag_colors_speed),
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    0 to R.string.plag_colors_speed_still,
                    1 to R.string.plag_colors_speed_slow,
                    2 to R.string.plag_colors_speed_normal,
                    3 to R.string.plag_colors_speed_fast
                ).forEach { (value, label) ->
                    FilterChip(
                        selected = AllSettings.plagColorSpeed.state == value,
                        onClick = { AllSettings.plagColorSpeed.save(value) },
                        label = { Text(stringResource(label)) }
                    )
                }
            }
            if (saved.mode == PlagColorMode.RAINBOW) {
                SwitchLine(
                    title = stringResource(R.string.plag_colors_rainbow_anim),
                    summary = stringResource(R.string.plag_colors_rainbow_anim_summary),
                    checked = AllSettings.plagRainbowAnim.state,
                    onChange = { AllSettings.plagRainbowAnim.save(it) }
                )
            }
            SwitchLine(
                title = stringResource(R.string.plag_colors_flame),
                summary = stringResource(R.string.plag_colors_flame_summary),
                checked = AllSettings.plagColorFlame.state,
                onChange = { AllSettings.plagColorFlame.save(it) }
            )
            SwitchLine(
                title = stringResource(R.string.plag_colors_accent),
                summary = stringResource(R.string.plag_colors_accent_summary),
                checked = saved.accent,
                onChange = { AllSettings.plagColorAccent.save(it) }
            )
            SwitchLine(
                title = stringResource(R.string.plag_colors_outline),
                summary = stringResource(R.string.plag_colors_outline_summary),
                checked = saved.outline,
                onChange = { AllSettings.plagColorOutline.save(it) }
            )
            SwitchLine(
                title = stringResource(R.string.plag_colors_surfaces),
                summary = stringResource(R.string.plag_colors_surfaces_summary),
                checked = saved.surfaces,
                onChange = { AllSettings.plagColorSurfaces.save(it) }
            )
            if (saved.mode != PlagColorMode.GRAPHITE) {
                SwitchLine(
                    title = stringResource(R.string.plag_colors_shift),
                    summary = stringResource(R.string.plag_colors_shift_summary),
                    checked = AllSettings.plagColorShift.state,
                    onChange = { AllSettings.plagColorShift.save(it) }
                )
            }
        }

        if (owned) {
            Text(
                text = when {
                    viaFree -> stringResource(
                        R.string.plag_colors_free_note,
                        PlagColors.FREE_UNTIL.dayOfMonth,
                        PlagColors.FREE_UNTIL.monthValue,
                        TokiAuthLicense.PRICE_COLORS_BRL
                    )
                    viaAdmin -> stringResource(R.string.plag_colors_owner_admin)
                    else -> stringResource(R.string.plag_colors_owner, info?.name.orEmpty())
                },
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant
            )
        } else {
            var buyName by remember(account?.username) { mutableStateOf(account?.username.orEmpty()) }
            Text(
                text = stringResource(R.string.plag_colors_locked, TokiAuthLicense.PRICE_COLORS_BRL),
                style = MaterialTheme.typography.bodyMedium
            )
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = buyName,
                onValueChange = { buyName = it.take(16) },
                singleLine = true,
                label = { Text(text = stringResource(R.string.plag_colors_buy_name)) }
            )
            Text(
                text = stringResource(R.string.plag_colors_buy_hint),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )
            if (shopFailed) {
                Text(
                    text = stringResource(R.string.tokiauth_license_shop_failed),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    shape = PlagCorners.buttonShape,
                    modifier = Modifier.weight(1f),
                    enabled = buyName.isNotBlank(),
                    onClick = { shopFailed = !TokitoLinks.open(context, TokiAuthLicense.buyColorsUrl(buyName)) }
                ) {
                    Text(
                        text = stringResource(R.string.plag_colors_buy, TokiAuthLicense.PRICE_COLORS_BRL),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(shape = PlagCorners.buttonShape, onClick = { keyDialog = true }) {
                    Text(text = stringResource(R.string.tokiauth_license_have_key))
                }
            }
        }
    }

    if (editing >= 0) {
        val unit = when (editing) {
            0 -> AllSettings.plagColorA
            1 -> AllSettings.plagColorB
            else -> AllSettings.plagColorC
        }
        val controller = rememberColorPickerController(initialColor = Color(unit.getValue()))
        ColorPickerDialog(
            colorController = controller,
            onCancel = { editing = -1 },
            onConfirm = { color ->
                unit.save(color.copy(alpha = 1f).toArgb())
                editing = -1
            },
            showAlpha = false
        )
    }

    if (keyDialog) {
        ColorsKeyDialog(onDismiss = { keyDialog = false })
    }
}

/** One of the four choices: a small live preview of the kind of colors and its name */
@Composable
private fun ModeTile(
    mode: PlagColorMode,
    palette: PlagPalette,
    phase: () -> Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(PlagCorners.of(14.dp))
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .then(
                    if (mode == PlagColorMode.OFF) {
                        Modifier.background(scheme.surfaceVariant, shape)
                    } else {
                        Modifier.plagGradientFill(palette.copy(mode = mode), shape, phase)
                    }
                )
                .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) scheme.primary else scheme.outlineVariant,
                    shape = shape
                )
        )
        Text(
            text = stringResource(
                when (mode) {
                    PlagColorMode.OFF -> R.string.plag_colors_mode_off
                    PlagColorMode.RAINBOW -> R.string.plag_colors_mode_rainbow
                    PlagColorMode.GRADIENT -> R.string.plag_colors_mode_gradient
                    PlagColorMode.GRAPHITE -> R.string.plag_colors_mode_graphite
                }
            ),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A line of the page: the title and what it does, with its switch */
@Composable
private fun SwitchLine(
    title: String,
    summary: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = summary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Fallback of the purchase: a phone whose browser did not bring the player back can paste the key by hand */
@Composable
private fun ColorsKeyDialog(
    onDismiss: () -> Unit
) {
    var key by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    SimpleAlertDialog(
        title = stringResource(R.string.plag_colors_key_title),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.plag_colors_key_text),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = key,
                    onValueChange = {
                        key = it.take(700)
                        error = false
                    },
                    maxLines = 3,
                    isError = error,
                    label = { Text(text = stringResource(R.string.tokiauth_license_key_label)) },
                    placeholder = { Text(text = stringResource(R.string.tokiauth_license_key_hint)) },
                    supportingText = {
                        if (error) Text(text = stringResource(R.string.plag_colors_key_invalid))
                    }
                )
            }
        },
        confirmText = stringResource(R.string.tokiauth_license_activate),
        onConfirm = {
            if (TokiAuthLicense.activateColors(key)) onDismiss() else error = true
        },
        onCancel = onDismiss,
        onDismissRequest = onDismiss
    )
}
