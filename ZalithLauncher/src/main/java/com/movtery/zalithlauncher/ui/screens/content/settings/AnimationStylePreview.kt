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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.components.AnimatedRow
import com.movtery.zalithlauncher.ui.components.TitleAndSummary
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.CardPosition
import com.movtery.zalithlauncher.ui.screens.content.settings.layouts.SettingsCard
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.theme.PlagCorners
import kotlinx.coroutines.delay

/**
 * Plag Launcher: four little cards that play the chosen animation again every time the style changes
 * or the button is pressed, so the style can be seen without leaving the settings.
 */
@Composable
internal fun AnimationStylePreview(
    position: CardPosition,
    modifier: Modifier = Modifier
) {
    val style = AllSettings.launcherAnimationStyle.state
    val enabled = AllSettings.launcherSwapAnimEnabled.state
    var shown by remember { mutableStateOf(false) }
    var replay by remember { mutableIntStateOf(0) }

    //hides the cards, waits a little and shows them again with the animation of the style
    LaunchedEffect(style, replay) {
        shown = false
        delay(260)
        shown = true
    }

    SettingsCard(
        modifier = modifier,
        position = position
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TitleAndSummary(
                title = stringResource(R.string.plag_anim_style_preview_title),
                summary = stringResource(R.string.plag_anim_style_preview_summary)
            )

            AnimatedRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp),
                isVisible = shown,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                repeat(4) { index ->
                    AnimatedItem { ctx ->
                        val color = MaterialTheme.colorScheme.primary
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .animated(ctx)
                                .clip(RoundedCornerShape(PlagCorners.of(16.dp)))
                                .background(color.copy(alpha = 0.16f + index * 0.08f))
                                .border(
                                    border = BorderStroke(1.dp, color.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(PlagCorners.of(16.dp))
                                )
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { replay++ },
                enabled = enabled
            ) {
                Text(text = stringResource(R.string.plag_anim_style_preview_play))
            }
        }
    }
}
