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

package com.movtery.zalithlauncher.ui.screens.content.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.wardrobe.cape.capeLocalResByAlias
import com.movtery.zalithlauncher.ui.components.ExpandableCard
import com.movtery.zalithlauncher.ui.components.LittleTextLabel
import com.movtery.zalithlauncher.viewmodel.WardrobeCapeViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

@Composable
fun WardrobeCapeContent(
    isVisible: Boolean,
    listState: LazyListState,
    state: WardrobeCapeUiState,
    viewModel: WardrobeCapeViewModel,
    columnCount: Int,
    renderWidthPx: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val capeRenderer = remember(context) { WardrobeThumbnailRenderer(context) }
    var capesExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(isVisible, capeRenderer, state.capes, renderWidthPx) {
        if (!isVisible || state.capes.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
        state.capes.forEach { slot ->
            try {
                capeRenderer.render(WardrobeThumbnailSpec.Cape(slot), renderWidthPx)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 可见槽位仍会按需重试，预热失败不阻断后续条目
            }
        }
    }

    val capeRows = remember(state.capes, columnCount) { state.capes.chunked(columnCount) }

    Column(modifier = modifier) {
        if (capeRows.isNotEmpty()) {
            ExpandableCard(
                title = {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = stringResource(R.string.wardrobe_cape_library))

                        LittleTextLabel(
                            text = (state.capes.size - 1).toString(),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                },
                expanded = capesExpanded,
                onExpandedChange = { capesExpanded = it }
            ) {
                WardrobeSlotGridRows(
                    rows = capeRows,
                    columnCount = columnCount
                ) { slot ->
                    val selected = state.selectedCapeSlot?.id == slot.id
                    // 选中的不可应用槽位在卡片下方说明原因
                    val tooltipText = if (
                        selected && !slot.inUse && !slot.ownedByCurrent &&
                        slot.id != WARDROBE_EMPTY_CAPE_SLOT_ID &&
                        state.account?.isMicrosoftAccount() == true
                    ) {
                        stringResource(R.string.wardrobe_cape_not_owned)
                    } else {
                        null
                    }
                    WardrobeCapeSlotCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.68f),
                        slot = slot,
                        selected = selected,
                        dimmed = !slot.inUse && !slot.ownedByCurrent &&
                                slot.id != WARDROBE_EMPTY_CAPE_SLOT_ID &&
                                state.account?.isMicrosoftAccount() == true,
                        renderer = capeRenderer,
                        renderWidthPx = renderWidthPx,
                        tooltipText = tooltipText,
                        onClick = { viewModel.selectCapeSlot(slot.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun WardrobeCapeSlotCard(
    slot: WardrobeCapeSlot,
    selected: Boolean,
    dimmed: Boolean,
    renderer: WardrobeThumbnailRenderer,
    renderWidthPx: Int,
    tooltipText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    WardrobeSlotCardScaffold(
        selected = selected,
        inUse = slot.inUse,
        tooltipText = tooltipText,
        onClick = onClick,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .alpha(if (dimmed) 0.5f else 1f)
            ) {
                StaticPetModelView(
                    modifier = Modifier.fillMaxSize(),
                    spec = WardrobeThumbnailSpec.Cape(slot),
                    renderer = renderer,
                    renderWidthPx = renderWidthPx,
                    contentDescription = capeSlotDisplayName(slot)
                )

                if (slot.inUse) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(20.dp),
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = CircleShape,
                    ) {
                        Icon(
                            modifier = Modifier
                                .padding(4.dp)
                                .size(16.dp),
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                        )
                    }
                }
            }
        }

        WardrobeSlotBanner(
            modifier = Modifier.align(Alignment.BottomCenter),
            text = capeSlotDisplayName(slot),
        )
    }
}

@Composable
private fun capeSlotDisplayName(slot: WardrobeCapeSlot): String {
    if (slot.id == WARDROBE_EMPTY_CAPE_SLOT_ID) return stringResource(R.string.cape_name_none)
    return capeLocalResByAlias(slot.alias)?.let { stringResource(it) } ?: slot.alias
}