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

package com.movtery.zalithlauncher.ui.screens.content.home.server

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.context.COPY_LABEL_SERVER_IP
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.ImePanContainer
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.MenuButtonLayout
import com.movtery.zalithlauncher.ui.components.MenuSwitchButton
import com.movtery.zalithlauncher.ui.components.MenuTextButton
import com.movtery.zalithlauncher.ui.components.OwnOutlinedTextField
import com.movtery.zalithlauncher.ui.components.SimpleAlertDialog
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.screens.content.elements.DisabledAlpha
import com.movtery.zalithlauncher.ui.screens.content.elements.VersionIconImage
import com.movtery.zalithlauncher.ui.screens.content.home.CardIconShape
import com.movtery.zalithlauncher.ui.screens.content.home.version.VersionCardDir
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.copyText

/** 服务器卡片设置对话框宿主 */
@Composable
fun ServerCardSettingsHost(
    cardId: String,
    onDismiss: () -> Unit
) {
    val states by ServerCardManager.cards.collectAsStateWithLifecycle()
    val record = remember(states, cardId) {
        states.firstOrNull { it.record.cardId == cardId }?.record
    } ?: run {
        onDismiss()
        return
    }

    ServerCardSettingsDialog(
        record = record,
        onDismissRequest = onDismiss
    )
}

@Composable
private fun ServerCardSettingsDialog(
    record: ServerCardRecord,
    onDismissRequest: () -> Unit
) {
    val cardId = record.cardId
    val context = LocalContext.current

    var cardName by remember(cardId) { mutableStateOf(record.name) }
    var launchConfig by remember(cardId) { mutableStateOf(record.toLaunchConfig()) }

    CardDialogFrame(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.home_server_card_settings),
                style = MaterialTheme.typography.titleMedium
            )

            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fadeEdge(state = scrollState)
                    .weight(1f, fill = false)
                    .verticalScrollWithBar(state = scrollState)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OwnOutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = cardName,
                    onValueChange = { cardName = it },
                    label = { Text(text = stringResource(R.string.servers_list_add_server_name)) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large
                )

                // 服务器地址
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.servers_list_add_server_ip),
                        style = MaterialTheme.typography.labelMedium
                    )
                    MenuTextButton(
                        text = record.cardId,
                        onClick = {
                            copyText(
                                label = COPY_LABEL_SERVER_IP,
                                text = record.cardId,
                                context = context
                            )
                        },
                        appendLayout = {
                            Icon(
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .size(24.dp),
                                painter = painterResource(R.drawable.ic_copy_all_filled),
                                contentDescription = stringResource(R.string.servers_list_copy_server_address)
                            )
                        }
                    )
                }

                RefreshDialogItem(
                    modifier = Modifier.fillMaxWidth(),
                    cardId = cardId
                )

                ServerCardLaunchSettings(
                    config = launchConfig,
                    onConfigChange = { launchConfig = it }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FilledTonalButton(
                    modifier = Modifier.weight(1f),
                    onClick = onDismissRequest
                ) {
                    MarqueeText(text = stringResource(R.string.generic_cancel))
                }
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = launchConfig.isComplete(),
                    onClick = {
                        if (ServerCardManager.updateSettings(cardId, cardName, launchConfig)) {
                            onDismissRequest()
                        }
                    }
                ) {
                    MarqueeText(text = stringResource(R.string.generic_confirm))
                }
            }
        }
    }
}

/** 新建与编辑共用的快速启动配置 */
@Composable
internal fun ServerCardLaunchSettings(
    config: ServerCardLaunchConfig,
    onConfigChange: (ServerCardLaunchConfig) -> Unit
) {
    var showVersionPicker by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.saves_manage_quick_play),
                style = MaterialTheme.typography.labelMedium
            )
            MenuSwitchButton(
                text = stringResource(R.string.home_server_card_quick_launch),
                switch = config.quickLaunchEnabled,
                onSwitch = { onConfigChange(config.copy(quickLaunchEnabled = it)) }
            )
        }

        CompositionLocalProvider(
            LocalMinimumInteractiveComponentSize provides 0.dp
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    enabled = config.quickLaunchEnabled,
                    selected = config.versionMode == ServerCardVersionMode.CURRENT,
                    onClick = {
                        onConfigChange(config.copy(versionMode = ServerCardVersionMode.CURRENT))
                    },
                    label = {
                        Text(text = stringResource(R.string.home_server_card_version_current))
                    }
                )
                FilterChip(
                    enabled = config.quickLaunchEnabled,
                    selected = config.versionMode == ServerCardVersionMode.SPECIFIC,
                    onClick = {
                        onConfigChange(config.copy(versionMode = ServerCardVersionMode.SPECIFIC))
                    },
                    label = {
                        Text(text = stringResource(R.string.home_server_card_version_specific))
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = config.versionMode == ServerCardVersionMode.SPECIFIC
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.download_addon_filter_game_version),
                    style = MaterialTheme.typography.labelMedium
                )
                MenuTextButton(
                    text = config.versionName ?: stringResource(R.string.generic_unspecified),
                    enabled = config.quickLaunchEnabled,
                    onClick = { showVersionPicker = true },
                    appendLayout = {
                        Icon(
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .size(24.dp)
                                .alpha(if (config.quickLaunchEnabled) 1f else DisabledAlpha),
                            painter = painterResource(R.drawable.ic_settings_filled),
                            contentDescription = null
                        )
                    }
                )
            }
        }
    }

    if (showVersionPicker) {
        val versions by VersionsManager.versions.collectAsStateWithLifecycle()
        val usableVersions = remember(versions) { versions.filter { it.isValid() } }
        if (usableVersions.isEmpty()) {
            SimpleAlertDialog(
                title = stringResource(R.string.download_addon_filter_game_version),
                text = stringResource(R.string.versions_manage_no_versions),
                onDismiss = { showVersionPicker = false }
            )
        } else {
            VersionPickerDialog(
                versions = usableVersions,
                boundVersionName = config.versionName,
                onPick = { version ->
                    onConfigChange(
                        config.copy(
                            versionMode = ServerCardVersionMode.SPECIFIC,
                            dir = VersionCardDir.fromGameHome(version.getGameHome()),
                            versionName = version.getVersionName()
                        )
                    )
                    showVersionPicker = false
                },
                onDismissRequest = { showVersionPicker = false }
            )
        }
    }
}

/** 版本选择对话框 */
@Composable
private fun VersionPickerDialog(
    versions: List<Version>,
    boundVersionName: String?,
    onPick: (Version) -> Unit,
    onDismissRequest: () -> Unit
) {
    CardDialogFrame(onDismissRequest = onDismissRequest) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.download_addon_filter_game_version),
                style = MaterialTheme.typography.titleMedium
            )

            CompositionLocalProvider(
                LocalMinimumInteractiveComponentSize provides 0.dp
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(versions, key = { it.getVersionName() }) { version ->
                        MenuButtonLayout(
                            onClick = { onPick(version) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VersionIconImage(
                                modifier = Modifier
                                    .padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
                                    .size(36.dp)
                                    .clip(CardIconShape),
                                version = version
                            )
                            MarqueeText(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(all = 12.dp),
                                text = version.getVersionName(),
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (version.getVersionName() == boundVersionName) {
                                Icon(
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .size(20.dp),
                                    painter = painterResource(R.drawable.ic_check),
                                    tint = MaterialTheme.colorScheme.primary,
                                    contentDescription = null
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RefreshDialogItem(
    cardId: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val inFlight by ServerCardManager.inFlightCards.collectAsStateWithLifecycle()
    val refreshFailedText = stringResource(R.string.home_server_card_refresh_failed)

    MenuTextButton(
        modifier = modifier,
        text = stringResource(R.string.generic_refresh),
        onClick = {
            ServerCardManager.refresh(cardId, manual = true) { success ->
                if (!success) {
                    Toast.makeText(context, refreshFailedText, Toast.LENGTH_SHORT).show()
                }
            }
        },
        appendLayout = {
            if (cardId in inFlight) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(24.dp)
                )
            } else {
                Icon(
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(24.dp),
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = stringResource(R.string.generic_refresh)
                )
            }
        }
    )
}

@Composable
internal fun CardDialogFrame(
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit
) {
    AppDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(decorFitsSystemWindows = false)
    ) {
        ImePanContainer(
            modifier = Modifier
                .heightIn(max = rememberDialogMaxHeight())
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(all = 6.dp)
                    .heightIn(max = (maxHeight - 12.dp).coerceAtMost(rememberDialogMaxHeight()))
                    .wrapContentHeight(),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                content()
            }
        }
    }
}
