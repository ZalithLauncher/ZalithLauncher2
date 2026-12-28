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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.getAccountTypeName
import com.movtery.zalithlauncher.game.account.isMicrosoftAccount
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinModelType
import com.movtery.zalithlauncher.game.download.addon.platform.Platform
import com.movtery.zalithlauncher.ui.components.ExpandableCard
import com.movtery.zalithlauncher.ui.components.LittleTextLabel
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.screens.content.elements.PlayerFace
import com.movtery.zalithlauncher.ui.theme.cardTitleColor
import com.movtery.zalithlauncher.ui.theme.itemColor
import com.movtery.zalithlauncher.ui.theme.onItemColor
import com.movtery.zalithlauncher.viewmodel.WardrobeSkinViewModel

/** CustomSkinLoader 在 Modrinth 与 CurseForge 上的项目 ID。 */
internal const val CSL_MODRINTH_PROJECT_ID = "idMHQ4n2"
internal const val CSL_CURSEFORGE_PROJECT_ID = "286924"

@Composable
fun WardrobeSkinContent(
    state: WardrobeSkinUiState,
    viewModel: WardrobeSkinViewModel,
    columnCount: Int,
    renderWidthPx: Int,
    contentPadding: PaddingValues,
    onOpenProjectPage: (projectId: String, platform: Platform) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    val context = LocalContext.current
    val thumbnailRenderer = remember(context) { WardrobeThumbnailRenderer(context) }
    var libraryExpanded by remember { mutableStateOf(true) }
    var defaultsExpanded by remember { mutableStateOf(true) }
    var onlineExpanded by remember { mutableStateOf(true) }
    val skinPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::onAddSkinPicked)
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
        modifier = modifier,
        state = listState,
        contentPadding = contentPadding,
    ) {
        if (libraryRows.isNotEmpty()) {
            item(key = "skin_library") {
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
                    WardrobeSlotGridRows(
                        rows = libraryRows,
                        columnCount = columnCount
                    ) { slot ->
                        if (slot == null) {
                            AddSkinCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.68f),
                                onClick = { skinPicker.launch(arrayOf("image/png")) }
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.68f),
                                slot = slot,
                                selected = selected,
                                renderer = thumbnailRenderer,
                                renderWidthPx = renderWidthPx,
                                tooltipText = tooltipText,
                                onClick = { viewModel.selectSlot(slot.id) },
                                onEdit = { viewModel.editSlot(slot.id) },
                                onDelete = { viewModel.requestDelete(slot.id) }
                            )
                        }
                    }
                }
            }
        }

        if (onlineRows.isNotEmpty()) {
            item(key = "online_library") {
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
                    WardrobeSlotGridRows(
                        rows = onlineRows,
                        columnCount = columnCount
                    ) { slot ->
                        val selected = state.selectedSlot?.id == slot.id
                        WardrobeSlotCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.68f),
                            slot = slot,
                            selected = selected,
                            renderer = thumbnailRenderer,
                            renderWidthPx = renderWidthPx,
                            tooltipText = null,
                            onClick = { viewModel.selectSlot(slot.id) },
                            onEdit = {},
                            onDelete = {}
                        )
                    }
                }
            }
        }

        if (defaultRows.isNotEmpty()) {
            item(key = "defaults_library") {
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
                    WardrobeSlotGridRows(
                        rows = defaultRows,
                        columnCount = columnCount
                    ) { slot ->
                        val selected = state.selectedSlot?.id == slot.id
                        WardrobeSlotCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.68f),
                            slot = slot,
                            selected = selected,
                            renderer = thumbnailRenderer,
                            renderWidthPx = renderWidthPx,
                            tooltipText = null,
                            onClick = { viewModel.selectSlot(slot.id) },
                            onEdit = {},
                            onDelete = {},
                            onArmModelChange = { viewModel.setDefaultSkinModel(slot.id, it) }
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
        HDWarningDialog(
            dismissHdWarning = viewModel::dismissHdWarning,
            confirmHdWarning = viewModel::confirmHdWarning,
            onOpenProjectPage = onOpenProjectPage
        )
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
    onArmModelChange: ((SkinModelType) -> Unit)? = null
) {
    /** 是否可以进行编辑 */
    val actionable = slot.group == WardrobeGroup.LIBRARY && slot.id != WARDROBE_EMPTY_SLOT_ID

    WardrobeSlotCardScaffold(
        selected = selected,
        inUse = slot.inUse,
        tooltipText = tooltipText,
        onClick = onClick,
        modifier = modifier
    ) {
        SlotCardSurface(
            slot = slot,
            renderer = renderer,
            renderWidthPx = renderWidthPx,
            showActions = actionable && selected,
            onEdit = onEdit,
            onDelete = onDelete,
            armModel = if (selected && slot.group == WardrobeGroup.DEFAULT) slot.model else null,
            onArmModelChange = onArmModelChange
        )
    }
}

@Composable
private fun SlotCardSurface(
    slot: WardrobeSlot,
    renderer: WardrobeThumbnailRenderer,
    renderWidthPx: Int,
    showActions: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    armModel: SkinModelType? = null,
    onArmModelChange: ((SkinModelType) -> Unit)? = null
) {
    Box(modifier = Modifier.fillMaxSize()) {
        StaticPetModelView(
            modifier = Modifier.fillMaxSize(),
            spec = WardrobeThumbnailSpec.Skin(slot),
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
                subText = slot.ownerAccountType?.let { type ->
                    getAccountTypeName(type)
                }
            )
        }

        if (armModel != null && onArmModelChange != null) {
            ArmModelToggle(
                modifier = Modifier.align(Alignment.BottomCenter),
                current = armModel,
                onSelect = onArmModelChange
            )
        }

        if (showActions) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                IconButton(
                    modifier = Modifier.size(32.dp),
                    onClick = onDelete
                ) {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(R.drawable.ic_delete_filled),
                        contentDescription = stringResource(R.string.generic_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
                IconButton(
                    modifier = Modifier.size(32.dp),
                    onClick = onEdit
                ) {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(R.drawable.ic_edit_filled),
                        contentDescription = stringResource(R.string.generic_edit)
                    )
                }
            }
        }
    }
}

/** 选中默认皮肤时的臂型切换按钮：显示当前臂型，点击在粗/细臂间切换 */
@Composable
private fun ArmModelToggle(
    current: SkinModelType,
    onSelect: (SkinModelType) -> Unit,
    modifier: Modifier = Modifier
) {
    val (label, target) = if (current == SkinModelType.ALEX) {
        stringResource(R.string.account_change_skin_arm_slim) to SkinModelType.STEVE
    } else {
        stringResource(R.string.account_change_skin_arm_wide) to SkinModelType.ALEX
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = cardTitleColor(),
        contentColor = onItemColor(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            Surface(
                onClick = { onSelect(target) },
                shape = CircleShape,
                color = itemColor(false),
                contentColor = onItemColor()
            ) {
                MarqueeText(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    text = label,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun AddSkinCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {    Surface(
        modifier = modifier,
        onClick = onClick,
        color = itemColor(),
        contentColor = onItemColor(),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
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
