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
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.content.account

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.influencedByBackgroundColor
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.theme.cardTitleColor
import com.movtery.zalithlauncher.ui.theme.itemColor
import com.movtery.zalithlauncher.ui.theme.onItemColor
import com.movtery.zalithlauncher.viewmodel.WardrobeViewModel

@Composable
fun WardrobeContent(
    isVisible: Boolean,
    viewModel: WardrobeViewModel,
    onOpenProjectPage: (projectId: String, platform: Platform) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = rememberAnimatedContext(isVisible = isVisible)
    val shellState by viewModel.shellUiState.collectAsStateWithLifecycle()
    val skinState by viewModel.skins.uiState.collectAsStateWithLifecycle()
    val capeState by viewModel.capes.uiState.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    BoxWithConstraints(
        modifier = modifier.animated(ctx)
    ) {
        val availableWidth = (maxWidth - 48.dp).coerceAtLeast(WARDROBE_SLOT_MIN_WIDTH_DP.dp)
        val columnCount = computeWardrobeColumnCount(availableWidth.value)
        // 槽位物理宽决定缩略图渲染档位，与列数同源计算保证平铺一致
        val density = LocalDensity.current
        val renderWidthPx = computeWardrobeRenderWidthPx(
            slotWidthDp = computeWardrobeSlotWidthDp(availableWidth.value, columnCount),
            density = density.density
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(end = 12.dp, bottom = 12.dp)
        ) {
            if (shellState.hasCapes) {
                item(key = "cabinet_tabs") {
                    WardrobeCabinetTabs(
                        cabinet = shellState.cabinet,
                        onSelect = viewModel::selectCabinet
                    )
                }
            }

            when (shellState.cabinet) {
                WardrobeCabinet.CAPE -> {
                    item(key = "capes_content") {
                        WardrobeCapeContent(
                            isVisible = isVisible,
                            listState = listState,
                            state = capeState,
                            viewModel = viewModel.capes,
                            columnCount = columnCount,
                            renderWidthPx = renderWidthPx
                        )
                    }
                }

                WardrobeCabinet.SKIN -> {
                    item(key = "skins_content") {
                        WardrobeSkinContent(
                            isVisible = isVisible,
                            listState = listState,
                            state = skinState,
                            viewModel = viewModel.skins,
                            columnCount = columnCount,
                            renderWidthPx = renderWidthPx,
                            onOpenProjectPage = onOpenProjectPage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WardrobeCabinetTabs(
    cabinet: WardrobeCabinet,
    onSelect: (WardrobeCabinet) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        SecondaryTabRow(
            containerColor = influencedByBackgroundColor(
                color = cardTitleColor(),
                influencedAlpha = 0.5f * (LauncherSettings.launcherBackgroundOpacity.state.toFloat() / 100f)
            ),
            selectedTabIndex = if (cabinet == WardrobeCabinet.SKIN) 0 else 1
        ) {
            Tab(
                selected = cabinet == WardrobeCabinet.SKIN,
                onClick = { onSelect(WardrobeCabinet.SKIN) },
                text = { MarqueeText(text = stringResource(R.string.wardrobe_cabinet_skins)) }
            )
            Tab(
                selected = cabinet == WardrobeCabinet.CAPE,
                onClick = { onSelect(WardrobeCabinet.CAPE) },
                text = { MarqueeText(text = stringResource(R.string.wardrobe_cabinet_capes)) }
            )
        }
    }
}

@Composable
fun <T> WardrobeSlotGridRows(
    rows: List<List<T>>,
    columnCount: Int,
    slotContent: @Composable (T) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { slots ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                slots.forEach { slot ->
                    Box(modifier = Modifier.weight(1f)) {
                        slotContent(slot)
                    }
                }
                repeat(columnCount - slots.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun WardrobeSlotCardScaffold(
    selected: Boolean,
    inUse: Boolean,
    tooltipText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val borderWidth by animateDpAsState(
        when {
            selected -> 4.dp
            inUse -> 1.5.dp
            else -> (-1).dp
        }
    )
    val tooltipState = rememberTooltipState(isPersistent = true)
    LaunchedEffect(selected, tooltipText) {
        if (selected && tooltipText != null) tooltipState.show() else tooltipState.dismiss()
    }

    TooltipBox(
        modifier = modifier,
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            positioning = TooltipAnchorPosition.Below
        ),
        tooltip = {
            PlainTooltip {
                Text(text = tooltipText ?: "")
            }
        },
        state = tooltipState,
        enableUserInput = false
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    this.selected = selected
                },
            onClick = onClick,
            color = itemColor(),
            contentColor = onItemColor(),
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(borderWidth, MaterialTheme.colorScheme.primary)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                content = content
            )
        }
    }
}

@Composable
fun WardrobeSlotBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = cardTitleColor()
    ) {
        MarqueeText(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            text = text,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center
        )
    }
}