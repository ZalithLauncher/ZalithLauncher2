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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.getAccountTypeName
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.ui.components.ExpandableCard
import com.movtery.zalithlauncher.ui.components.LittleTextLabel
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.screens.content.elements.PlayerFace
import com.movtery.zalithlauncher.ui.screens.main.control_editor.InfoLayoutTextItem
import com.movtery.zalithlauncher.ui.theme.cardTitleColor
import com.movtery.zalithlauncher.ui.theme.itemColor
import com.movtery.zalithlauncher.ui.theme.onItemColor
import com.movtery.zalithlauncher.viewmodel.AccountManageViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** CustomSkinLoader 在 Modrinth 上的项目 ID */
private const val CSL_MODRINTH_PROJECT_ID = "idMHQ4n2"
/** CustomSkinLoader 在 CurseForge 上的项目 ID */
private const val CSL_CURSEFORGE_PROJECT_ID = "286924"

@Composable
fun WardrobeContent(
    isVisible: Boolean,
    viewModel: AccountManageViewModel,
    state: WardrobeUiState,
    onOpenProjectPage: (projectId: String, platform: Platform) -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = rememberAnimatedContext(isVisible = isVisible)
    val context = LocalContext.current
    val thumbnailRenderer = remember(context) { WardrobeThumbnailRenderer(context) }
    val listState = rememberLazyListState()
    var libraryExpanded by remember { mutableStateOf(true) }
    var defaultsExpanded by remember { mutableStateOf(true) }
    var onlineExpanded by remember { mutableStateOf(true) }
    val skinPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::onAddSkinPicked)
    }

    val thumbnailSlots = remember(state.emptySlot, state.library, state.defaults, state.online) {
        buildList {
            state.emptySlot?.let(::add)
            addAll(state.library)
            addAll(state.defaults)
            addAll(state.online)
        }
    }
    BoxWithConstraints(
        modifier = modifier.animated(ctx)
    ) {
        val availableWidth = (maxWidth - 48.dp).coerceAtLeast(WARDROBE_SLOT_MIN_WIDTH_DP.dp)
        val columnCount = computeWardrobeColumnCount(availableWidth.value)
        val density = LocalDensity.current
        val renderWidthPx = remember(availableWidth, columnCount, density) {
            computeWardrobeRenderWidthPx(
                slotWidthDp = computeWardrobeSlotWidthDp(availableWidth.value, columnCount),
                density = density.density
            )
        }
        LaunchedEffect(isVisible, thumbnailRenderer, thumbnailSlots, renderWidthPx) {
            if (!isVisible || thumbnailSlots.isEmpty()) return@LaunchedEffect
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
            thumbnailSlots.forEach { slot ->
                try {
                    thumbnailRenderer.render(slot, renderWidthPx)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // 可见槽位仍会按需重试，预热失败不阻断后续条目
                }
            }
        }
        val libraryItems = remember(state.emptySlot, state.library) {
            buildList {
                add(null) // 添加皮肤
                state.emptySlot?.let(::add) // 空槽位
                addAll(state.library)
            }
        }
        val libraryRows = libraryItems.chunked(columnCount)
        val defaultRows = state.defaults.chunked(columnCount)
        val onlineRows = state.online.chunked(columnCount)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(end = 12.dp, bottom = 12.dp)
        ) {
            if (libraryRows.isNotEmpty()) {
                item(key = "library_card") {
                    ExpandableCard(
                        title = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(text = stringResource(R.string.wardrobe_skin_library))

                                LittleTextLabel(
                                    text = state.library.size.toString(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        },
                        expanded = libraryExpanded,
                        onExpandedChange = { libraryExpanded = it }
                    ) {
                        WardrobeSlotRows(
                            rows = libraryRows,
                            columnCount = columnCount,
                            renderWidthPx = renderWidthPx,
                            state = state,
                            renderer = thumbnailRenderer,
                            onAdd = { skinPicker.launch(arrayOf("image/png")) },
                            onSelect = viewModel::selectSlot,
                            onEdit = viewModel::editSlot,
                            onDelete = viewModel::requestDelete
                        )
                    }
                }
            }

            if (onlineRows.isNotEmpty()) {
                item(key = "online_card") {
                    ExpandableCard(
                        title = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(text = stringResource(R.string.wardrobe_online_library))

                                LittleTextLabel(
                                    text = state.online.size.toString(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        },
                        expanded = onlineExpanded,
                        onExpandedChange = { onlineExpanded = it },
                        modifier = Modifier.padding(top = 12.dp)
                    ) {
                        WardrobeSlotRows(
                            rows = onlineRows,
                            columnCount = columnCount,
                            renderWidthPx = renderWidthPx,
                            state = state,
                            renderer = thumbnailRenderer,
                            onAdd = {},
                            onSelect = viewModel::selectSlot,
                            onEdit = {},
                            onDelete = {}
                        )
                    }
                }
            }

            if (defaultRows.isNotEmpty()) {
                item(key = "defaults_card") {
                    ExpandableCard(
                        title = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(text = stringResource(R.string.wardrobe_default_library))

                                LittleTextLabel(
                                    text = state.defaults.size.toString(),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        },
                        expanded = defaultsExpanded,
                        onExpandedChange = { defaultsExpanded = it },
                        modifier = Modifier.padding(top = 12.dp)
                    ) {
                        WardrobeSlotRows(
                            rows = defaultRows,
                            columnCount = columnCount,
                            renderWidthPx = renderWidthPx,
                            state = state,
                            renderer = thumbnailRenderer,
                            onAdd = {},
                            onSelect = viewModel::selectSlot,
                            onEdit = {},
                            onDelete = {}
                        )
                    }
                }
            }
        }
    }

    state.editor?.let { editor ->
        WardrobeSkinEditorDialog(
            skinState = editor.skin,
            onSkinStateChange = viewModel::updateEditorSkin,
            isImportingSkin = editor.importing,
            isSaving = editor.saving,
            onSkinPicked = viewModel::onEditorSkinPicked,
            onDismissRequest = viewModel::dismissEditor,
            onConfirm = { _, _ -> viewModel.confirmEditor() }
        )
    }

    state.deletion?.let { deletion ->
        SimpleAlertDialog(
            title = stringResource(R.string.wardrobe_delete_title),
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = stringResource(R.string.wardrobe_delete_message))
                    if (deletion.offlineAccounts.isNotEmpty()) {
                        Text(text = stringResource(R.string.wardrobe_delete_offline_accounts))

                        deletion.offlineAccounts.forEach { acc ->
                            SimpleAccountItemLayout(account = acc)
                        }
                    }
                }
            },
            confirmText = stringResource(R.string.generic_delete),
            onConfirm = viewModel::confirmDelete,
            onCancel = viewModel::dismissDelete,
            onDismissRequest = viewModel::dismissDelete
        )
    }

    if (state.hdWarning) {
        val openProject = { projectId: String, platform: Platform ->
            viewModel.dismissHdWarning()
            onOpenProjectPage(projectId, platform)
        }
        SimpleAlertDialog(
            title = stringResource(R.string.wardrobe_hd_warning_title),
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = stringResource(R.string.wardrobe_hd_warning_message))
                    Text(text = stringResource(R.string.wardrobe_hd_warning_get_mod))
                    InfoLayoutTextItem(
                        modifier = Modifier.fillMaxWidth(),
                        title = Platform.MODRINTH.displayName,
                        onClick = { openProject(CSL_MODRINTH_PROJECT_ID, Platform.MODRINTH) }
                    )
                    InfoLayoutTextItem(
                        modifier = Modifier.fillMaxWidth(),
                        title = Platform.CURSEFORGE.displayName,
                        onClick = { openProject(CSL_CURSEFORGE_PROJECT_ID, Platform.CURSEFORGE) }
                    )
                }
            },
            confirmText = stringResource(R.string.generic_anyway),
            onConfirm = viewModel::confirmHdWarning,
            onCancel = viewModel::dismissHdWarning,
            onDismissRequest = viewModel::dismissHdWarning
        )
    }
}

@Composable
private fun SimpleAccountItemLayout(
    account: Account,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 44.dp,
    showAccountType: Boolean = true,
) {
    Surface(
        modifier = modifier,
        color = itemColor(false),
        contentColor = onItemColor(),
        shape = MaterialTheme.shapes.large,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape = MaterialTheme.shapes.large)
                .padding(start = 8.dp)
                .padding(all = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PlayerFace(
                modifier = Modifier.align(Alignment.CenterVertically),
                account = account,
                avatarSize = avatarSize,
            )

            Column(
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .weight(1f)
            ) {
                Text(text = account.username)

                if (showAccountType) {
                    Text(
                        text = getAccountTypeName(account),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun WardrobeSlotRows(
    rows: List<List<WardrobeSlot?>>,
    columnCount: Int,
    renderWidthPx: Int,
    state: WardrobeUiState,
    renderer: WardrobeThumbnailRenderer,
    onAdd: () -> Unit,
    onSelect: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { slots ->
            WardrobeSlotRow(
                slots = slots,
                columnCount = columnCount,
                renderWidthPx = renderWidthPx,
                state = state,
                renderer = renderer,
                onAdd = onAdd,
                onSelect = onSelect,
                onEdit = onEdit,
                onDelete = onDelete
            )
        }
    }
}

@Composable
private fun WardrobeSlotRow(
    slots: List<WardrobeSlot?>,
    columnCount: Int,
    renderWidthPx: Int,
    state: WardrobeUiState,
    renderer: WardrobeThumbnailRenderer,
    onAdd: () -> Unit,
    onSelect: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        slots.forEach { slot ->
            Box(modifier = Modifier.weight(1f)) {
                val slotModifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
                if (slot == null) {
                    AddSkinCard(
                        modifier = slotModifier,
                        onClick = onAdd
                    )
                } else {
                    val selected = state.selectedSlot?.id == slot.id
                    // 选中的不可应用槽位在卡片下方说明原因
                    val tooltipText = if (
                        selected && slot.hd && !slot.inUse &&
                        state.account?.isMicrosoftAccount() == true
                    ) {
                        stringResource(R.string.wardrobe_hd_requires_offline)
                    } else {
                        null
                    }
                    WardrobeSlotCard(
                        modifier = slotModifier,
                        slot = slot,
                        selected = selected,
                        renderer = renderer,
                        renderWidthPx = renderWidthPx,
                        tooltipText = tooltipText,
                        onClick = { onSelect(slot.id) },
                        onEdit = { onEdit(slot.id) },
                        onDelete = { onDelete(slot.id) }
                    )
                }
            }
        }
        repeat(columnCount - slots.size) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AddSkinCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        onClick = onClick,
        color = itemColor(),
        contentColor = onItemColor(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                modifier = Modifier.size(32.dp),
                painter = painterResource(R.drawable.ic_add),
                contentDescription = null
            )
            MarqueeText(
                text = stringResource(R.string.wardrobe_add_skin),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WardrobeSlotCard(
    slot: WardrobeSlot,
    selected: Boolean,
    renderer: WardrobeThumbnailRenderer,
    renderWidthPx: Int,
    tooltipText: String?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    /** 是否可以进行编辑 */
    val actionable = slot.group == WardrobeGroup.LIBRARY && slot.id != WARDROBE_EMPTY_SLOT_ID
    val borderWidth by animateDpAsState(
        targetValue = when {
            selected -> 4.dp
            slot.inUse -> 1.5.dp
            else -> (-1).dp
        },
        label = "WardrobeSlotBorderWidth"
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
        SlotCardSurface(
            slot = slot,
            selected = selected,
            renderer = renderer,
            renderWidthPx = renderWidthPx,
            showActions = actionable && selected,
            borderWidth = borderWidth,
            onClick = onClick,
            onEdit = onEdit,
            onDelete = onDelete
        )
    }
}

@Composable
private fun SlotCardSurface(
    slot: WardrobeSlot,
    selected: Boolean,
    renderer: WardrobeThumbnailRenderer,
    renderWidthPx: Int,
    showActions: Boolean,
    borderWidth: Dp,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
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
            modifier = Modifier.fillMaxSize()
        ) {
            StaticPetModelView(
                modifier = Modifier.fillMaxSize(),
                slot = slot,
                renderer = renderer,
                renderWidthPx = renderWidthPx,
                contentDescription = slot.displayName
            )

            if (slot.hd) {
                LittleTextLabel(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    text = "HD",
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                )
            }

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

            // 空槽位标注“未指定”banner
            if (slot.id == WARDROBE_EMPTY_SLOT_ID) {
                WardrobeSlotBanner(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    text = stringResource(R.string.generic_unspecified),
                )
            }

            //  在线皮肤库槽位
            if (slot.group == WardrobeGroup.ONLINE && slot.ownerName != null) {
                WardrobeSlotBanner(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    text = slot.ownerName,
                )
            }

            if (showActions) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        modifier = Modifier.size(32.dp),
                        onClick = onDelete
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete_outlined),
                            contentDescription = stringResource(R.string.generic_delete),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }

                    IconButton(
                        modifier = Modifier.size(32.dp),
                        onClick = onEdit
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit_outlined),
                            contentDescription = stringResource(R.string.generic_edit)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WardrobeSlotBanner(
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