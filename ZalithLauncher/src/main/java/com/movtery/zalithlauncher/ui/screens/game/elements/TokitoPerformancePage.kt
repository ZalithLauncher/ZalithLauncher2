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

package com.movtery.zalithlauncher.ui.screens.game.elements

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import com.movtery.zalithlauncher.ui.components.NeonSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.launch.FpsGovernorState
import com.movtery.zalithlauncher.game.launch.getSocName
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.setting.enums.OptimizationMode
import com.movtery.zalithlauncher.setting.enums.ResolutionRule
import com.movtery.zalithlauncher.setting.unit.floatRange
import com.movtery.zalithlauncher.tokito.TokitoPerf
import com.movtery.zalithlauncher.tokito.TokitoRestart
import com.movtery.zalithlauncher.tokito.TokitoStream
import com.movtery.zalithlauncher.ui.theme.FpsLight
import com.movtery.zalithlauncher.ui.components.MenuListLayout
import com.movtery.zalithlauncher.ui.components.MenuSliderLayout
import com.movtery.zalithlauncher.ui.components.MenuSwitchButton
import com.movtery.zalithlauncher.ui.components.PlagBoosterCard
import com.movtery.zalithlauncher.ui.screens.content.elements.MemoryPreview
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.ensureCustomResolutionInitialized
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Plag Launcher: the Performance tab of the game menu.
 *
 * Left: what is happening now (FPS in real time, the time of each frame, the chart) and what the phone has
 * (hardware, memory, battery). Right: what can be changed (the optimization mode, render distance, resolution) and
 * the Recording and Live preset and the Plag Booster.
 *
 * Nothing here pretends to overclock: it shows real numbers and changes real settings.
 */
@Composable
internal fun TokitoPerformancePage(
    fps: Int,
    fpsHistory: List<Int>,
    fpsMax: Int,
    fpsMin: Int,
    onRefreshWindowSize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = cardColor(false)
    val contentColor = onCardColor()
    val mode = AllSettings.launcherOptimizationMode.state
    val context = LocalContext.current
    val rule = AllSettings.resolutionRule.state

    //Plag Launcher: two columns when the panel is wide, one column that scrolls when it is narrow (the menu is small now)
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        //--------------------------------------------------------------------------------------- what is happening
        val live: @Composable ColumnScope.() -> Unit = {
            SectionTitle(stringResource(R.string.perf_live_title))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    //the numbers are plain; the light beside them has the color of the level (rainbow from 100 FPS)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FpsLight(fps = fps, diameter = 16.dp)
                        Text(
                            text = if (fps > 0) fps.toString() else "—",
                            style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black)
                        )
                    }
                    Text(
                        text = stringResource(R.string.perf_live_fps_unit),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.padding(top = 4.dp))
                    //the time of each frame: 1000 / FPS
                    Text(
                        text = if (fps > 0) {
                            stringResource(R.string.perf_frame_time_value, String.format(Locale.US, "%.1f", 1000f / fps))
                        } else {
                            stringResource(R.string.perf_frame_time_wait)
                        },
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.perf_frame_time),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (fpsHistory.isNotEmpty()) {
                    FpsChart(history = fpsHistory, fpsMax = fpsMax, fpsMin = fpsMin)
                }
            }
            LiveStatus(mode)

            SectionTitle(stringResource(R.string.perf_hardware_title))
            HardwareInfo()

            FluidCard()
        }

        //-------------------------------------------------------------------------------------- what can be changed
        val change: @Composable ColumnScope.() -> Unit = {
            SectionTitle(stringResource(R.string.plag_opt_title))
            //Plag Launcher: one automatic profile (the modes Live, PVP, Brutal and Survival are gone)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = stringResource(R.string.plag_opt_strong),
                    style = MaterialTheme.typography.titleSmall
                )
                Switch(
                    checked = mode.isActive,
                    onCheckedChange = { on ->
                        AllSettings.launcherOptimizationMode.save(if (on) OptimizationMode.BRUTAL else OptimizationMode.OFF)
                    }
                )
            }
            Text(
                text = stringResource(R.string.plag_opt_strong_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            //Plag Booster: free memory, steady clocks, cooling (see PlagBooster for what it really does)
            PlagBoosterCard(modifier = Modifier.fillMaxWidth())

            SectionTitle(stringResource(R.string.perf_render_distance_title))
            val distance = AllSettings.perfRenderDistance.state
            MenuSliderLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.perf_render_distance_title),
                value = distance,
                valueRange = AllSettings.perfRenderDistance.floatRange,
                onValueChange = { AllSettings.perfRenderDistance.updateState(it) },
                onValueChangeFinished = { AllSettings.perfRenderDistance.save(it) },
                suffix = " " + stringResource(R.string.perf_render_distance_unit),
                color = color,
                contentColor = contentColor
            )
            Text(
                text = stringResource(
                    if (distance == 0) R.string.perf_render_distance_auto else R.string.perf_render_distance_next
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (distance != 0) {
                TextButton(shape = PlagCorners.buttonShape, onClick = { TokitoRestart.ask(TokitoRestart.Reason.MENU) }) {
                    Text(stringResource(R.string.game_action_restart))
                }
            }

            SectionTitle(stringResource(R.string.game_section_resolution))
            // 分辨率规则
            MenuListLayout(
                modifier = Modifier.fillMaxWidth(),
                title = stringResource(R.string.settings_renderer_resolution_rule_title),
                items = ResolutionRule.entries,
                currentItem = rule,
                onItemChange = { entry ->
                    AllSettings.resolutionRule.save(entry)
                    // 自定义分辨率尚未初始化时，以屏幕真实宽高填充
                    if (entry == ResolutionRule.CUSTOM) {
                        ensureCustomResolutionInitialized(context)
                    }
                    onRefreshWindowSize()
                },
                getItemText = { stringResource(it.nameRes) },
                color = color,
                contentColor = contentColor,
            )
            when (rule) {
                // 百分比分辨率
                ResolutionRule.PERCENTAGE -> {
                    MenuSliderLayout(
                        modifier = Modifier.fillMaxWidth(),
                        title = stringResource(R.string.settings_renderer_resolution_scale_title),
                        value = AllSettings.resolutionRatio.state,
                        valueRange = AllSettings.resolutionRatio.floatRange,
                        onValueChange = { value ->
                            AllSettings.resolutionRatio.updateState(value)
                        },
                        onValueChangeFinished = { value ->
                            AllSettings.resolutionRatio.save(value)
                            onRefreshWindowSize()
                        },
                        suffix = "%",
                        color = color,
                        contentColor = contentColor,
                    )
                }
                // 自定义分辨率
                ResolutionRule.CUSTOM -> CustomResolutionContent(onValueCommitted = onRefreshWindowSize)
                else -> Text(
                    text = stringResource(R.string.game_screen_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionTitle(stringResource(R.string.game_section_refresh))
            //请求最高刷新率
            MenuSwitchButton(
                modifier = Modifier.fillMaxWidth(),
                text = stringResource(R.string.settings_renderer_max_refresh_rate_title),
                switch = AllSettings.requestMaxRefreshRate.state,
                onSwitch = { AllSettings.requestMaxRefreshRate.save(it) },
                color = color,
                contentColor = contentColor,
            )
        }

        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = live
                )
                Column(
                    modifier = Modifier
                        .weight(1.1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = change
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                live()
                change()
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------------- hardware

/** What this phone really has: model, chip, cores, memory (free and used by the game) and battery */
@Composable
private fun HardwareInfo() {
    val context = LocalContext.current
    val soc by produceState(initialValue = Build.HARDWARE) {
        //reading the name of the chip starts a small process: not on the main thread
        value = withContext(Dispatchers.IO) { runCatching { getSocName() }.getOrDefault(Build.HARDWARE) }
    }
    val battery by produceState(initialValue = BatteryNow(null, null)) {
        while (isActive) {
            value = readBattery(context)
            delay(5000L)
        }
    }
    val ram by produceState(initialValue = "") {
        while (isActive) {
            value = readRam(context)
            delay(3000L)
        }
    }

    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PlagCorners.of(16.dp)))
            .background(cs.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        InfoRow(
            stringResource(R.string.perf_hw_device),
            "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        )
        InfoRow(stringResource(R.string.perf_hw_chip), soc)
        InfoRow(stringResource(R.string.perf_hw_cores), Runtime.getRuntime().availableProcessors().toString())
        if (ram.isNotEmpty()) InfoRow(stringResource(R.string.perf_hw_ram), ram)
        InfoRow(
            stringResource(R.string.perf_hw_battery),
            batteryText(battery)
        )
        InfoRow(
            stringResource(R.string.perf_hw_screen),
            if (FpsGovernorState.displayHz > 0) "${FpsGovernorState.displayHz} Hz" else stringResource(R.string.plag_booster_unknown)
        )
        Text(
            modifier = Modifier.padding(top = 4.dp),
            text = stringResource(R.string.perf_hw_game_ram),
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant
        )
        MemoryPreview(
            modifier = Modifier.fillMaxWidth(),
            mainColor = cs.primary.copy(alpha = 0.7f),
            backgroundColor = cs.surfaceVariant.copy(alpha = 0.7f),
            textStyle = MaterialTheme.typography.labelSmall,
            usedText = { used, total -> "${used.toInt()}MB / ${total.toInt()}MB" }
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            modifier = Modifier.weight(0.45f),
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            modifier = Modifier.weight(1f),
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium
        )
    }
}

private data class BatteryNow(val tempC: Float?, val level: Int?)

@Composable
private fun batteryText(now: BatteryNow): String {
    val unknown = stringResource(R.string.plag_booster_unknown)
    val level = now.level?.let { "$it%" }
    val temp = now.tempC?.let { String.format(Locale.US, "%.1f °C", it) }
    return when {
        level != null && temp != null -> "$level · $temp"
        level != null -> level
        temp != null -> temp
        else -> unknown
    }
}

/** The battery data comes from the system broadcast that is always on (no permission needed) */
private fun readBattery(context: Context): BatteryNow {
    val intent: Intent? = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()
    if (intent == null) return BatteryNow(null, null)
    val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return BatteryNow(
        tempC = if (temperature == Int.MIN_VALUE) null else temperature / 10f,
        level = if (level >= 0 && scale > 0) (level * 100 / scale) else null
    )
}

/** "3.1 GB free of 7.4 GB" */
private fun readRam(context: Context): String {
    val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return ""
    val info = ActivityManager.MemoryInfo()
    return runCatching {
        manager.getMemoryInfo(info)
        context.getString(
            R.string.plag_booster_ram_value,
            Formatter.formatShortFileSize(context, info.availMem),
            Formatter.formatShortFileSize(context, info.totalMem),
            if (info.totalMem > 0) (100 - info.availMem * 100 / info.totalMem).toInt() else 0
        )
    }.getOrDefault("")
}

// ---------------------------------------------------------------------------------------------- fluidity

/**
 * Fluidity and adaptation: the launcher lightens its own effects when a frame takes too long, and the game keeps the
 * FPS steady by itself (it follows the heat and what the phone holds, on a rate that the screen shows evenly).
 */
@Composable
private fun FluidCard() {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PlagCorners.of(16.dp)))
            .background(cs.surfaceVariant.copy(alpha = 0.45f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.plag_fluid_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        CaptureSwitchRow(
            text = stringResource(R.string.plag_adaptive_fps_title),
            checked = AllSettings.plagAdaptiveFps.state,
            onChange = { AllSettings.plagAdaptiveFps.save(it) }
        )
        CaptureSwitchRow(
            text = stringResource(R.string.plag_adaptive_ui_title),
            checked = AllSettings.plagAdaptiveUi.state,
            onChange = { AllSettings.plagAdaptiveUi.save(it) }
        )
        Text(
            text = stringResource(R.string.plag_adaptive_fps_summary),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
    }
}

/** One line of the fluidity card: the text and its switch */
@Composable
private fun CaptureSwitchRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
