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

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.OwnOutlinedTextField
import com.movtery.zalithlauncher.ui.components.SingleLineTextCheck
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.utils.string.isEmptyOrBlank
import com.movtery.zalithlauncher.utils.string.isNotEmptyOrBlank
import com.movtery.zalithlauncher.utils.string.stripColorCodes

/** 两步式服务器卡片新建对话框 */
@Composable
fun ServerCardCreationDialog(
    onDismissRequest: () -> Unit,
    onCardAdded: (String) -> Unit
) {
    val defaultCardName = stringResource(R.string.servers_list_add_server_default_name)

    /** 当前进行的步骤 */
    var step by remember { mutableIntStateOf(1) }

    var cardName by remember { mutableStateOf("") }
    var serverIp by remember { mutableStateOf("") }
    var ipTouched by remember { mutableStateOf(false) }
    var launchConfig by remember { mutableStateOf(ServerCardLaunchConfig()) }

    val cardStates by ServerCardManager.cards.collectAsStateWithLifecycle()
    val normalizedName = cardName.stripColorCodes().trim()
    val normalizedIp = serverIp.trim()

    val ipEmpty = normalizedIp.isEmpty()
    val duplicateServer = normalizedIp.isNotEmpty() && cardStates.any {
        it.record.cardId == normalizedIp
    }

    val showIpError = ipTouched && (ipEmpty || duplicateServer)
    val serverInfoValid = !ipEmpty && !duplicateServer

    CardDialogFrame(onDismissRequest = onDismissRequest) {
        BackHandler(enabled = step == 2) {
            step = 1
        }

        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_card_add_server),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = stringResource(R.string.generic_step, step, 2),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismissRequest) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.generic_close)
                    )
                }
            }

            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fadeEdge(state = scrollState)
                    .weight(1f, fill = false)
                    .verticalScrollWithBar(state = scrollState)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (step == 1) {
                    OwnOutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = cardName,
                        onValueChange = { cardName = it },
                        label = {
                            Text(text = stringResource(R.string.servers_list_add_server_name))
                        },
                        placeholder = if (cardName.isEmptyOrBlank()) {
                            @Composable {
                                Text(text = defaultCardName)
                            }
                        } else null,
                        singleLine = true,
                        shape = MaterialTheme.shapes.large
                    )

                    SingleLineTextCheck(
                        text = serverIp,
                        onSingleLined = { serverIp = it }
                    )

                    OwnOutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = serverIp,
                        onValueChange = {
                            serverIp = it
                            ipTouched = true
                        },
                        isError = showIpError,
                        label = {
                            Text(text = stringResource(R.string.servers_list_add_server_ip))
                        },
                        supportingText = if (showIpError) {
                            @Composable {
                                when {
                                    duplicateServer -> Text(
                                        text = stringResource(R.string.home_server_card_duplicate)
                                    )
                                    ipEmpty -> Text(text = stringResource(R.string.generic_cannot_empty))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = MaterialTheme.shapes.large
                    )
                } else {
                    ServerCardLaunchSettings(
                        config = launchConfig,
                        onConfigChange = { launchConfig = it }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FilledTonalButton(
                    modifier = Modifier.weight(1f),
                    enabled = step == 2,
                    onClick = { step = 1 }
                ) {
                    MarqueeText(text = stringResource(R.string.generic_previous))
                }
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = if (step == 1) serverInfoValid else {
                        serverInfoValid && launchConfig.isComplete()
                    },
                    onClick = {
                        if (step == 1) {
                            step = 2
                        } else {
                            val added = ServerCardManager.addCard(
                                name = normalizedName.takeIf { it.isNotEmptyOrBlank() } ?: defaultCardName,
                                serverIp = normalizedIp,
                                launchConfig = launchConfig
                            )
                            if (added) {
                                onCardAdded(normalizedIp)
                                onDismissRequest()
                            } else {
                                step = 1
                            }
                        }
                    }
                ) {
                    MarqueeText(
                        text = stringResource(if (step == 1) R.string.generic_next else R.string.generic_done)
                    )
                }
            }
        }
    }
}
