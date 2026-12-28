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

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.movtery.petlib.PetAnimation
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.wardrobe.skin.SkinModelType
import com.movtery.zalithlauncher.game.account.wardrobe.skin.toArmModel
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.PetModelView
import com.movtery.zalithlauncher.ui.components.RadioCard
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.screens.main.control_editor.InfoLayoutTextItem
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.itemColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun WardrobeSkinEditorDialog(
    skinState: ChangeSkin.ChangeSkinData,
    onSkinStateChange: (ChangeSkin) -> Unit,
    isImportingSkin: Boolean,
    isSaving: Boolean,
    onSkinPicked: (Uri) -> Unit,
    onDismissRequest: () -> Unit,
    onConfirm: (File, SkinModelType) -> Unit
) {
    val skinPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(onSkinPicked)
    }
    val previewSkin by produceState<ByteArray?>(null, skinState.cacheFile) {
        value = withContext(Dispatchers.IO) {
            runCatching { skinState.cacheFile.readBytes() }.getOrNull()
        }
    }
    val previewArm = skinState.data.getModelType().toArmModel()
    val busy = isImportingSkin || isSaving

    val compact = LocalWindowInfo.current.containerDpSize.width < 600.dp

    AppDialog(
        onDismissRequest = { if (!busy) onDismissRequest() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .padding(16.dp)
                .heightIn(max = rememberDialogMaxHeight())
                .fillMaxHeight()
                .fillMaxWidth(if (compact) 0.92f else 0.6f),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(6.dp)
                    .heightIn(max = (maxHeight - 12.dp).coerceAtMost(rememberDialogMaxHeight())),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val preview: @Composable () -> Unit = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(MaterialTheme.shapes.large)
                                .background(itemColor(false)),
                            contentAlignment = Alignment.Center
                        ) {
                            previewSkin?.let { skin ->
                                PetModelView(
                                    modifier = Modifier.fillMaxSize(),
                                    skin = skin,
                                    arm = previewArm,
                                    animation = PetAnimation.Walking,
                                    animationSpeed = 0.8f,
                                    gazeEnabled = false
                                )
                            }
                        }
                    }
                    val controls: @Composable () -> Unit = {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            InfoLayoutTextItem(
                                modifier = Modifier.fillMaxWidth(),
                                title = stringResource(R.string.account_change_skin),
                                icon = {
                                    if (isImportingSkin) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            modifier = Modifier.size(22.dp),
                                            painter = painterResource(R.drawable.ic_upload),
                                            contentDescription = null
                                        )
                                    }
                                },
                                onClick = { skinPicker.launch(arrayOf("image/png")) },
                                enabled = !busy
                            )

                            Text(
                                text = stringResource(R.string.account_change_skin_arm_style),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            val legacy = skinState.data is ChangeSkin.SkinModel.Rejected
                            RadioCard(
                                selected = skinState.data.getModelType() == SkinModelType.STEVE,
                                enabled = !legacy && !busy,
                                text = stringResource(R.string.account_change_skin_arm_wide),
                                onClick = {
                                    onSkinStateChange(
                                        skinState.copy(data = ChangeSkin.SkinModel.Model(SkinModelType.STEVE))
                                    )
                                }
                            )
                            RadioCard(
                                selected = skinState.data.getModelType() == SkinModelType.ALEX,
                                enabled = !legacy && !busy,
                                text = stringResource(R.string.account_change_skin_arm_slim),
                                onClick = {
                                    onSkinStateChange(
                                        skinState.copy(data = ChangeSkin.SkinModel.Model(SkinModelType.ALEX))
                                    )
                                }
                            )
                        }
                    }

                    if (compact) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f)) { preview() }
                            Box(modifier = Modifier.weight(1f)) { controls() }
                        }
                    } else {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { preview() }
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { controls() }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FilledTonalButton(
                            modifier = Modifier.weight(1f),
                            enabled = !busy,
                            onClick = onDismissRequest
                        ) {
                            Text(text = stringResource(R.string.generic_cancel))
                        }
                        Button(
                            modifier = Modifier.weight(1f),
                            enabled = !busy,
                            onClick = {
                                onConfirm(
                                    skinState.cacheFile,
                                    skinState.data.getModelTypeNullable() ?: SkinModelType.NONE
                                )
                            }
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(text = stringResource(R.string.generic_confirm))
                            }
                        }
                    }
                }
            }
        }
    }
}
