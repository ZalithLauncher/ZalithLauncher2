/*
 * Tokito Launcher
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com>, the Tokito Launcher creators and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.game.elements

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.launch.FpsGovernorState
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.FpsDisplayMode
import com.movtery.zalithlauncher.setting.enums.LoadingTheme
import com.movtery.zalithlauncher.setting.enums.OptimizationMode
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.tokito.TokitoRestart
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.components.FpsGreen
import com.movtery.zalithlauncher.ui.components.FpsRed
import com.movtery.zalithlauncher.ui.components.FpsYellow
import com.movtery.zalithlauncher.ui.components.MenuListLayout
import com.movtery.zalithlauncher.ui.components.MenuSliderLayout
import com.movtery.zalithlauncher.ui.components.MenuSwitchButton
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.ensureCustomResolutionInitialized
import com.movtery.zalithlauncher.viewmodel.GamepadViewModel
import com.movtery.zalithlauncher.tokito.TokitoStream

/*
 * Tokito Launcher: the pages of the game menu that are made of the settings the old two-sided menu had, now separated
 * by category: Game, Performance, Screen and Controls. Each page uses the whole width (two columns) because the menu is
 * a wide panel at the bottom of the screen.
 */

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        modifier = modifier.padding(start = 2.dp, top = 2.dp),
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold
    )
}

/** One item of the side panel over the game: it only matters while the panel itself is on */
@Composable
private fun StatsItemSwitch(
    textRes: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    color: Color,
    contentColor: Color
) {
    MenuSwitchButton(
        modifier = Modifier.fillMaxWidth(),
        text = stringResource(textRes),
        switch = checked,
        onSwitch = onChange,
        color = color,
        contentColor = contentColor,
        enabled = AllSettings.showStatsPanel.state
    )
}

/** A small rounded button with an icon on top and its name below */
@Composable
private fun ActionTile(
    iconRes: Int,
    label: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg = if (danger) cs.errorContainer.copy(alpha = 0.75f) else cs.surfaceVariant.copy(alpha = 0.55f)
    val fg = if (danger) cs.onErrorContainer else cs.onSurfaceVariant
    Column(
        modifier = modifier
            .width(108.dp)
            .clip(RoundedCornerShape(PlagCorners.of(16.dp)))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            modifier = Modifier.size(24.dp),
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = fg
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 2,
            textAlign = TextAlign.Center
        )
    }
}

/** The tab chips of the menu and the sub tabs of the controls: icon and name in a rounded pill */
@Composable
internal fun PillChip(
    selected: Boolean,
    iconRes: Int,
    text: String,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    compact: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) cs.primaryContainer else cs.surfaceVariant.copy(alpha = if (compact) 0.35f else 0.5f),
        label = "pillBg"
    )
    val fg by animateColorAsState(
        if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
        label = "pillFg"
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 10.dp else 13.dp, vertical = if (compact) 5.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            modifier = Modifier.size(if (compact) 15.dp else 17.dp),
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = fg
        )
        Text(
            text = text,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1
        )
        if (badge > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(cs.error)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badge > 99) "99+" else badge.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onError
                )
            }
        }
    }
}

// ----------------------------------------------------------------------------------------------------------- Game

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TokitoGamePage(
    enableTerracotta: Boolean,
    onOpenTerracottaMenu: () -> Unit,
    onSwitchLog: () -> Unit,
    onInputMethod: () -> Unit,
    onSendKeycode: () -> Unit,
    onForceClose: () -> Unit,
    onShowToast: (AndroidStringText, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = cardColor(false)
    val contentColor = onCardColor()
    //Plag Launcher: the menu is a small panel now, so the page is one column that scrolls
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
            SectionTitle(stringResource(R.string.game_section_actions))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionTile(R.drawable.ic_tk_keyboard, stringResource(R.string.game_menu_option_input_method), onClick = onInputMethod)
                ActionTile(R.drawable.ic_tk_key, stringResource(R.string.game_menu_option_send_keycode), onClick = onSendKeycode)
                ActionTile(R.drawable.ic_list_alt_check_outlined, stringResource(R.string.game_menu_option_switch_log), onClick = onSwitchLog)
                if (enableTerracotta) {
                    ActionTile(R.drawable.ic_link, stringResource(R.string.terracotta_menu), onClick = onOpenTerracottaMenu)
                }
                ActionTile(
                    R.drawable.ic_refresh,
                    stringResource(R.string.game_action_restart),
                    onClick = { TokitoRestart.ask(TokitoRestart.Reason.MENU) }
                )
                ActionTile(R.drawable.ic_tk_power, stringResource(R.string.game_button_force_close), danger = true, onClick = onForceClose)
            }
            SectionTitle(stringResource(R.string.game_section_ball))
            //开启菜单悬浮窗
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.game_menu_option_show_menu),
                switch = AllSettings.showMenuBall.state,
                onSwitch = { value ->
                    AllSettings.showMenuBall.save(value)
                    if (!value) {
                        onShowToast(
                            androidText(R.string.game_menu_option_show_menu_hided),
                            Toast.LENGTH_LONG
                        )
                    }
                },
                color = color,
                contentColor = contentColor,
            )
            //菜单悬浮窗不透明度
            MenuSliderLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.game_menu_option_menu_ball_opacity),
                value = AllSettings.menuBallOpacity.state,
                valueRange = AllSettings.menuBallOpacity.floatRange,
                onValueChange = { value ->
                    AllSettings.menuBallOpacity.updateState(value)
                },
                onValueChangeFinished = { value ->
                    AllSettings.menuBallOpacity.save(value)
                },
                suffix = "%",
                color = color,
                contentColor = contentColor,
                enabled = AllSettings.showMenuBall.state
            )
            //Plag Launcher: how much of the screen the menu takes (smaller shows more of the game around it)
            MenuSliderLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.plag_menu_size),
                value = AllSettings.gameMenuSize.state,
                valueRange = AllSettings.gameMenuSize.floatRange,
                onValueChange = { value ->
                    AllSettings.gameMenuSize.updateState(value)
                },
                onValueChangeFinished = { value ->
                    AllSettings.gameMenuSize.save(value)
                },
                suffix = "%",
                color = color,
                contentColor = contentColor
            )
            Text(
                text = stringResource(R.string.plag_menu_size_hint),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.6f)
            )
            //帧率显示
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.game_menu_option_switch_fps),
                switch = AllSettings.showFPS.state,
                onSwitch = { AllSettings.showFPS.save(it) },
                color = color,
                contentColor = contentColor
            )
            //帧率显示模式
            MenuListLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.game_menu_option_fps_display_mode),
                items = FpsDisplayMode.entries,
                currentItem = AllSettings.fpsDisplayMode.state,
                onItemChange = { entry ->
                    AllSettings.fpsDisplayMode.save(entry)
                },
                getItemText = { stringResource(it.nameRes) },
                color = color,
                contentColor = contentColor,
                enabled = AllSettings.showFPS.state
            )
            //Plag Launcher: the side panel over the game (RAM, battery, CPU, GPU and temperature), each item can be turned off
            SectionTitle(stringResource(R.string.plag_stats_title))
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.plag_stats_show),
                switch = AllSettings.showStatsPanel.state,
                onSwitch = { AllSettings.showStatsPanel.save(it) },
                color = color,
                contentColor = contentColor
            )
            StatsItemSwitch(R.string.plag_stats_ram, AllSettings.statsRam.state, { AllSettings.statsRam.save(it) }, color, contentColor)
            StatsItemSwitch(R.string.plag_stats_battery, AllSettings.statsBattery.state, { AllSettings.statsBattery.save(it) }, color, contentColor)
            StatsItemSwitch(R.string.plag_stats_cpu, AllSettings.statsCpu.state, { AllSettings.statsCpu.save(it) }, color, contentColor)
            StatsItemSwitch(R.string.plag_stats_gpu, AllSettings.statsGpu.state, { AllSettings.statsGpu.save(it) }, color, contentColor)
            StatsItemSwitch(R.string.plag_stats_temp, AllSettings.statsTemp.state, { AllSettings.statsTemp.save(it) }, color, contentColor)
            Text(
                text = stringResource(R.string.plag_stats_hint),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.6f)
            )
            //Plag Launcher: the look of the loading screen of the game (it shows the next time the game opens)
            SectionTitle(stringResource(R.string.boot_theme_title))
            MenuListLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.boot_theme_title),
                items = LoadingTheme.entries,
                currentItem = AllSettings.loadingTheme.state,
                onItemChange = { entry ->
                    AllSettings.loadingTheme.save(entry)
                },
                getItemText = { stringResource(it.nameRes) },
                color = color,
                contentColor = contentColor
            )
            Text(
                text = stringResource(R.string.boot_theme_hint),
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.6f)
            )
    }
}

@Composable
internal fun ModeCard(
    mode: OptimizationMode,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) cs.primaryContainer else cs.surfaceVariant.copy(alpha = 0.5f),
        label = "modeBg"
    )
    val fg by animateColorAsState(
        if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
        label = "modeFg"
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(PlagCorners.of(16.dp)))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (selected) cs.primary else fg.copy(alpha = 0.3f))
        )
        Text(
            text = stringResource(mode.chipRes),
            style = MaterialTheme.typography.titleSmall,
            color = fg,
            maxLines = 1
        )
    }
}

/** What the governor is doing now: the FPS limit, the screen Hz and the heat (with a colored dot) */
@Composable
internal fun LiveStatus(mode: OptimizationMode) {
    if (!mode.isActive) {
        Text(
            text = stringResource(R.string.perf_status_off),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val heat = FpsGovernorState.heat
    val heatName = stringResource(
        when (heat) {
            0 -> R.string.tokito_heat_0
            1 -> R.string.tokito_heat_1
            2 -> R.string.tokito_heat_2
            3 -> R.string.tokito_heat_3
            else -> R.string.tokito_heat_4
        }
    )
    val heatColor = when {
        heat <= 1 -> FpsGreen
        heat == 2 -> FpsYellow
        else -> FpsRed
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatPill(
            Modifier.weight(1f),
            stringResource(R.string.perf_stat_fps),
            if (FpsGovernorState.targetFps > 0) FpsGovernorState.targetFps.toString() else stringResource(R.string.perf_fps_unlimited)
        )
        StatPill(Modifier.weight(1f), stringResource(R.string.perf_stat_hz), FpsGovernorState.displayHz.toString() + " Hz")
        StatPill(Modifier.weight(1.2f), stringResource(R.string.perf_stat_heat), heatName, heatColor)
    }
    if (FpsGovernorState.danger) {
        Text(
            text = stringResource(R.string.tokito_danger_toast),
            style = MaterialTheme.typography.labelMedium,
            color = FpsRed
        )
    }
}

@Composable
internal fun StatPill(
    modifier: Modifier,
    label: String,
    value: String,
    dot: Color? = null
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(PlagCorners.of(14.dp)))
            .background(cs.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
            maxLines = 1
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (dot != null) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dot)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
