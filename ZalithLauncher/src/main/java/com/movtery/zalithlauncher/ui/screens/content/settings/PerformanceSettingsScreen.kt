/*
 * Tokito Launcher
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

package com.movtery.zalithlauncher.ui.screens.content.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.renderer.Renderers
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.tokito.TokitoAdpf
import com.movtery.zalithlauncher.tokito.TokitoPerf
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.AnimatedColumn
import com.movtery.zalithlauncher.ui.components.OptimizationPanel
import com.movtery.zalithlauncher.ui.components.PlagBoosterCard
import com.movtery.zalithlauncher.ui.components.TitleAndSummary
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.IntSliderSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.ListSettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCardColumn
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SwitchSettingsCard
import com.movtery.zalithlauncher.viewmodel.EventViewModel

/**
 * Plag Launcher: the Performance category. Everything about speed, heat and battery is here (it used to be
 * spread over the Renderer and Launcher categories): the Plag Booster, the optimization modes, the graphics and
 * frame options and the experimental ones. Every option has a real effect; the ones that the launcher cannot do
 * are not shown (see the note at the end).
 */
@Composable
fun PerformanceSettingsScreen(
    key: NestedNavKey.Settings,
    settingsScreenKey: TitledNavKey?,
    mainScreenKey: TitledNavKey?,
    @Suppress("UNUSED_PARAMETER") eventViewModel: EventViewModel,
) {
    BaseScreen(
        Triple(key, mainScreenKey, false),
        Triple(NormalNavKey.Settings.Performance, settingsScreenKey, false)
    ) { isVisible ->
        AnimatedColumn(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScrollWithBar(state = rememberScrollState())
                .padding(all = 12.dp),
            isVisible = isVisible
        ) {
            AnimatedItem { ctx ->
                SettingsCardColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx)
                ) {
                    PlagBoosterCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Top
                    )
                    SwitchSettingsCard(
                        modifier = Modifier.fillMaxWidth(),
                        position = CardPosition.Bottom,
                        unit = AllSettings.plagBoosterAuto,
                        title = stringResource(R.string.plag_booster_auto_title),
                        summary = stringResource(R.string.plag_booster_auto_summary)
                    )
                }
            }

            AnimatedItem { ctx ->
                SettingsCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx),
                    position = CardPosition.Single
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(all = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TitleAndSummary(
                            title = stringResource(R.string.tokito_opt_title),
                            summary = stringResource(R.string.tokito_opt_summary),
                            titleStyle = MaterialTheme.typography.titleSmall,
                            summaryStyle = MaterialTheme.typography.labelSmall
                        )
                        OptimizationPanel()
                    }
                }
            }

            AnimatedItem { ctx ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GroupTitle(R.string.perf_group_render)
                    PerformanceGraphicsCards()
                }
            }

            AnimatedItem { ctx ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GroupTitle(R.string.plag_fluid_title)
                    SettingsCardColumn(modifier = Modifier.fillMaxWidth()) {
                        SwitchSettingsCard(
                            modifier = Modifier.fillMaxWidth(),
                            position = CardPosition.Single,
                            unit = AllSettings.plagAdaptiveUi,
                            title = stringResource(R.string.plag_adaptive_ui_title),
                            summary = stringResource(R.string.plag_adaptive_ui_summary)
                        )
                    }
                }
            }

            AnimatedItem { ctx ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animated(ctx),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GroupTitle(R.string.perf_group_experimental)
                    PerformanceExperimentalCards()
                }
            }
        }
    }
}

@Composable
private fun GroupTitle(textRes: Int) {
    Text(
        modifier = Modifier
            .padding(start = 8.dp, top = 6.dp)
            .alpha(0.8f),
        text = stringResource(textRes),
        style = MaterialTheme.typography.labelLarge
    )
}

/**
 * The graphics and frame options: rendering mode, vertical sync, clouds, FPS ceiling, refresh rate of the screen,
 * resolution scale, full screen and the steady clock. Shared with the game menu.
 */
@Composable
fun PerformanceGraphicsCards() {
    val context = LocalContext.current
    val modeOn = AllSettings.perfBatteryMode.state || AllSettings.perfMaxFpsMode.state
    val supportedRates = remember { TokitoPerf.supportedRates(context) }

    SettingsCardColumn(modifier = Modifier.fillMaxWidth()) {
        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = AllSettings.renderer,
            items = Renderers.getRenderers(),
            title = stringResource(R.string.perf_render_mode_title),
            summary = stringResource(R.string.perf_render_mode_summary),
            getItemText = { it.getRendererName() },
            getItemId = { it.getUniqueIdentifier() },
            getItemSummary = { RendererSummaryLayout(it) }
        )

        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.perfVsync,
            enabled = !modeOn,
            title = stringResource(R.string.perf_vsync_title),
            summary = stringResource(R.string.perf_vsync_summary)
        )

        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            items = listOf(0, 1, 2, 3),
            currentId = AllSettings.perfClouds.state.toString(),
            defaultId = "0",
            title = stringResource(R.string.perf_clouds_title),
            summary = stringResource(R.string.perf_clouds_summary),
            getItemText = {
                stringResource(
                    when (it) {
                        1 -> R.string.perf_clouds_off
                        2 -> R.string.perf_clouds_fast
                        3 -> R.string.perf_clouds_fancy
                        else -> R.string.perf_clouds_auto
                    }
                )
            },
            getItemId = { it.toString() },
            onValueChange = { AllSettings.perfClouds.save(it) }
        )

        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            items = TokitoPerf.ceilingChoices,
            currentId = AllSettings.perfFpsCeiling.state.toString(),
            defaultId = "0",
            title = stringResource(R.string.perf_fps_ceiling_title),
            summary = stringResource(R.string.perf_fps_ceiling_summary),
            getItemText = {
                if (it == 0) stringResource(R.string.perf_fps_unlimited)
                else stringResource(R.string.perf_fps_value, it)
            },
            getItemId = { it.toString() },
            onValueChange = { AllSettings.perfFpsCeiling.save(it) }
        )

        ListSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            items = TokitoPerf.hzChoices(),
            currentId = AllSettings.perfDisplayHz.state.toString(),
            defaultId = "0",
            enabled = !modeOn,
            title = stringResource(R.string.perf_hz_title),
            summary = stringResource(R.string.perf_hz_summary, TokitoPerf.maxSelectableHz()),
            getItemText = { hz ->
                when {
                    hz == 0 -> stringResource(R.string.perf_hz_auto)
                    supportedRates.isEmpty() || hz in supportedRates -> stringResource(R.string.perf_hz_value, hz)
                    else -> stringResource(R.string.perf_hz_request, hz)
                }
            },
            getItemId = { it.toString() },
            getItemSummary = { hz ->
                if (hz != 0 && supportedRates.isNotEmpty() && hz !in supportedRates) {
                    Text(
                        modifier = Modifier.alpha(0.7f),
                        text = stringResource(R.string.perf_hz_request_note),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            },
            onValueChange = { AllSettings.perfDisplayHz.save(it) }
        )

        IntSliderSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.resolutionRatio,
            onValueChange = {
                //the scale only counts with the "Percentage" rule: choosing a value here is asking for it
                if (AllSettings.resolutionRule.getValue() != ResolutionRule.PERCENTAGE) {
                    AllSettings.resolutionRule.save(ResolutionRule.PERCENTAGE)
                }
            },
            title = stringResource(R.string.perf_resolution_title),
            summary = stringResource(R.string.perf_resolution_summary),
            valueRange = AllSettings.resolutionRatio.floatRange,
            suffix = "%",
            fineTuningControl = true
        )

        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.gameFullScreen,
            title = stringResource(R.string.settings_renderer_full_screen_title),
            summary = stringResource(R.string.settings_renderer_full_screen_summary)
        )

        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.requestMaxRefreshRate,
            title = stringResource(R.string.settings_renderer_max_refresh_rate_title),
            summary = stringResource(R.string.settings_renderer_max_refresh_rate_summary)
        )

        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = AllSettings.sustainedPerformance,
            title = stringResource(R.string.settings_renderer_sustained_performance_title),
            summary = stringResource(R.string.settings_renderer_sustained_performance_summary)
        )
    }
}

/**
 * The experimental options (Super Performance, Battery and Max FPS modes) and the engine tuning
 * (touch without delay, fast chunks, performance hints), then the honest note. Shared with the game menu.
 */
@Composable
fun PerformanceExperimentalCards() {
    SettingsCardColumn(modifier = Modifier.fillMaxWidth()) {
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = AllSettings.perfSuperMode,
            title = stringResource(R.string.perf_super_title),
            summary = stringResource(R.string.perf_super_summary)
        )
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            checked = AllSettings.perfBatteryMode.state,
            onCheckedChange = { TokitoPerf.setBatteryMode(it) },
            title = stringResource(R.string.perf_battery_title),
            summary = stringResource(R.string.perf_battery_summary)
        )
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            checked = AllSettings.perfMaxFpsMode.state,
            onCheckedChange = { TokitoPerf.setMaxFpsMode(it) },
            title = stringResource(R.string.perf_maxfps_title),
            summary = stringResource(R.string.perf_maxfps_summary)
        )
    }

    Text(
        modifier = Modifier
            .padding(start = 8.dp, top = 10.dp, bottom = 2.dp)
            .alpha(0.8f),
        text = stringResource(R.string.perf_group_engine),
        style = MaterialTheme.typography.labelLarge
    )

    SettingsCardColumn(modifier = Modifier.fillMaxWidth()) {
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Top,
            unit = AllSettings.perfZeroLatencyTouch,
            title = stringResource(R.string.perf_touch_title),
            summary = stringResource(R.string.perf_touch_summary)
        )
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Middle,
            unit = AllSettings.tokitoLightChunks,
            title = stringResource(R.string.perf_chunks_title),
            summary = stringResource(R.string.perf_chunks_summary)
        )
        val adpfOk = TokitoAdpf.supported()
        SwitchSettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Bottom,
            unit = AllSettings.perfAdpf,
            enabled = adpfOk,
            title = stringResource(R.string.perf_adpf_title),
            summary = stringResource(R.string.perf_adpf_summary) +
                    if (adpfOk) "" else "\n" + stringResource(R.string.perf_adpf_unsupported)
        )
    }

    SettingsCardColumn(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        SettingsCard(
            modifier = Modifier.fillMaxWidth(),
            position = CardPosition.Single
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(all = 16.dp)
            ) {
                TitleAndSummary(
                    title = stringResource(R.string.perf_not_available_title),
                    summary = stringResource(R.string.perf_not_available_text),
                    titleStyle = MaterialTheme.typography.titleSmall,
                    summaryStyle = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
