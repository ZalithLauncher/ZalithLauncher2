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

package com.movtery.zalithlauncher.note_weaver.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.viewmodel.NoteWeaverViewModel
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun NoteWeaverEffects(
    viewModel: NoteWeaverViewModel,
    modifier: Modifier = Modifier
) {
    val effects = viewModel.effects

    val listState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScrollWithBar(listState)
            .padding(all = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 滤波
        EffectSection(
            title = stringResource(R.string.note_weaver_effect_filter),
            checked = effects.filter.enabled,
            onCheckedChange = { enabled ->
                viewModel.updateEffects(effects.copy(filter = effects.filter.copy(enabled = enabled)))
                viewModel.saveEffects()
            }
        ) {
            LogFrequencySlider(
                title = stringResource(R.string.note_weaver_lowpass_cutoff),
                value = effects.filter.lowpassHz,
                enabled = effects.filter.enabled,
                onValueChange = { value ->
                    viewModel.updateEffects(effects.copy(filter = effects.filter.copy(lowpassHz = value)))
                },
                onValueChangeFinished = viewModel::saveEffects
            )
            LogFrequencySlider(
                title = stringResource(R.string.note_weaver_highpass_cutoff),
                value = effects.filter.highpassHz,
                enabled = effects.filter.enabled,
                onValueChange = { value ->
                    viewModel.updateEffects(effects.copy(filter = effects.filter.copy(highpassHz = value)))
                },
                onValueChangeFinished = viewModel::saveEffects
            )
        }

        // 回声
        EffectSection(
            title = stringResource(R.string.note_weaver_effect_echo),
            checked = effects.echo.enabled,
            onCheckedChange = { enabled ->
                viewModel.updateEffects(effects.copy(echo = effects.echo.copy(enabled = enabled)))
                viewModel.saveEffects()
            }
        ) {
            EffectSlider(
                title = stringResource(R.string.note_weaver_echo_delay),
                value = effects.echo.delayMs,
                valueRange = 10f..2000f,
                valueText = "${effects.echo.delayMs.roundToInt()} ms",
                enabled = effects.echo.enabled,
                onValueChange = { value ->
                    viewModel.updateEffects(effects.copy(echo = effects.echo.copy(delayMs = value)))
                },
                onValueChangeFinished = viewModel::saveEffects
            )
            EffectSlider(
                title = stringResource(R.string.note_weaver_echo_feedback),
                value = effects.echo.feedback,
                valueRange = 0f..0.9f,
                valueText = "${(effects.echo.feedback * 100).roundToInt()}%",
                enabled = effects.echo.enabled,
                onValueChange = { value ->
                    viewModel.updateEffects(effects.copy(echo = effects.echo.copy(feedback = value)))
                },
                onValueChangeFinished = viewModel::saveEffects
            )
            EffectSlider(
                title = stringResource(R.string.note_weaver_wet),
                value = effects.echo.wet,
                valueRange = 0f..1f,
                valueText = "${(effects.echo.wet * 100).roundToInt()}%",
                enabled = effects.echo.enabled,
                onValueChange = { value ->
                    viewModel.updateEffects(effects.copy(echo = effects.echo.copy(wet = value)))
                },
                onValueChangeFinished = viewModel::saveEffects
            )
        }

        // 混响
        EffectSection(
            title = stringResource(R.string.note_weaver_effect_reverb),
            checked = effects.reverb.enabled,
            onCheckedChange = { enabled ->
                viewModel.updateEffects(effects.copy(reverb = effects.reverb.copy(enabled = enabled)))
                viewModel.saveEffects()
            }
        ) {
            EffectSlider(
                title = stringResource(R.string.note_weaver_room_size),
                value = effects.reverb.roomSize,
                valueRange = 0f..1f,
                valueText = "${(effects.reverb.roomSize * 100).roundToInt()}%",
                enabled = effects.reverb.enabled,
                onValueChange = { value ->
                    viewModel.updateEffects(effects.copy(reverb = effects.reverb.copy(roomSize = value)))
                },
                onValueChangeFinished = viewModel::saveEffects
            )
            EffectSlider(
                title = stringResource(R.string.note_weaver_damping),
                value = effects.reverb.damping,
                valueRange = 0f..1f,
                valueText = "${(effects.reverb.damping * 100).roundToInt()}%",
                enabled = effects.reverb.enabled,
                onValueChange = { value ->
                    viewModel.updateEffects(effects.copy(reverb = effects.reverb.copy(damping = value)))
                },
                onValueChangeFinished = viewModel::saveEffects
            )
            EffectSlider(
                title = stringResource(R.string.note_weaver_wet),
                value = effects.reverb.wet,
                valueRange = 0f..1f,
                valueText = "${(effects.reverb.wet * 100).roundToInt()}%",
                enabled = effects.reverb.enabled,
                onValueChange = { value ->
                    viewModel.updateEffects(effects.copy(reverb = effects.reverb.copy(wet = value)))
                },
                onValueChangeFinished = viewModel::saveEffects
            )
        }
    }
}

@Composable
private fun EffectSection(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = title,
                    style = MaterialTheme.typography.titleMedium
                )
                Switch(checked = checked, onCheckedChange = onCheckedChange)
            }

            HorizontalDivider(
                modifier = Modifier.fillMaxWidth()
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun LogFrequencySlider(
    title: String,
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    val normalized = (ln(value.coerceIn(20f, 20_000f) / 20f) / ln(1000f)).coerceIn(0f, 1f)
    EffectSlider(
        title = title,
        value = normalized,
        valueRange = 0f..1f,
        valueText = formatFrequency(value),
        enabled = enabled,
        onValueChange = { onValueChange(20f * 1000f.pow(it)) },
        onValueChangeFinished = onValueChangeFinished
    )
}

private fun formatFrequency(value: Float): String = if (value >= 1000f) {
    "%.1f kHz".format(value / 1000f)
} else {
    "${value.roundToInt()} Hz"
}

@Composable
private fun EffectSlider(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    val state = rememberSliderState(value = value, trackRange = valueRange)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            modifier = Modifier.weight(3f),
            text = title,
            style = MaterialTheme.typography.bodyMedium
        )
        Slider(
            state = state,
            onValueChange = {
                state.value = it
                onValueChange(it)
            },
            onValueChangeFinished = onValueChangeFinished,
            enabled = enabled,
            modifier = Modifier.weight(6f),
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    enabled = enabled,
                    modifier = Modifier.height(36.dp)
                )
            }
        )
        Text(
            modifier = Modifier.weight(1f),
            text = valueText,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.End
        )
    }
}
