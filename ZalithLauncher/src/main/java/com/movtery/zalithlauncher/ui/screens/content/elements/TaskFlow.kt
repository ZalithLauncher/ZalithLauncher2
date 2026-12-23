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

package com.movtery.zalithlauncher.ui.screens.content.elements

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.coroutine.Task
import com.movtery.zalithlauncher.coroutine.TaskFlowInfo
import com.movtery.zalithlauncher.coroutine.TaskLogOutput
import com.movtery.zalithlauncher.coroutine.TaskStage
import com.movtery.zalithlauncher.coroutine.TaskSystem
import com.movtery.zalithlauncher.coroutine.TextInputRequest
import com.movtery.zalithlauncher.coroutine.TitledTask
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.SimpleEditDialog
import com.movtery.zalithlauncher.ui.components.TaskLogCard
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.resolveAndroidString
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.file.formatFileSize

@Composable
fun rememberInstallTargets(): State<Set<TaskFlowInfo.InstallTarget>> {
    return TaskSystem.installTargetsFlow.collectAsStateWithLifecycle(
        initialValue = TaskSystem.getInstallTargets()
    )
}

@Composable
fun TitleTaskFlowDialog(
    title: String,
    tasks: List<TitledTask>,
    onCancel: () -> Unit = {},
    onHide: (() -> Unit)? = null,
    logOutput: TaskLogOutput? = null
) {
    AppDialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = logOutput == null
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .heightIn(max = rememberDialogMaxHeight())
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .padding(all = 6.dp)
                    .heightIn(max = (maxHeight - 12.dp).coerceAtMost(rememberDialogMaxHeight()))
                    .wrapContentHeight()
                    .then(
                        if (logOutput != null) {
                            Modifier.fillMaxWidth(0.8f)
                        } else Modifier
                    ),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (logOutput == null) {
                        TaskFlowListColumn(
                            title = title,
                            tasks = tasks,
                            onHide = onHide,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    } else {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            TaskFlowListColumn(
                                title = title,
                                tasks = tasks,
                                onHide = onHide,
                                modifier = Modifier.weight(1f)
                            )
                            TaskLogCard(
                                logOutput = logOutput,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }

                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onCancel
                    ) {
                        MarqueeText(text = stringResource(R.string.generic_cancel))
                    }
                }
            }
        }
    }
}

/**
 * 全局文本输入请求对话框
 */
@Composable
fun TextInputRequestDialog(
    request: TextInputRequest
) {
    var value by remember(request) { mutableStateOf(request.initialValue) }
    val installTargets by rememberInstallTargets()
    val error = remember(request, value, installTargets) {
        request.validator(value)
    }

    SimpleEditDialog(
        title = resolveAndroidString(request.title).text,
        value = value,
        onValueChange = { value = it },
        isError = error != null,
        supportingText = error?.let { err -> { AndroidStringText(text = err) } },
        singleLine = true,
        onDismissRequest = {},
        onCancel = {
            request.cancel()
        },
        onConfirm = {
            if (error == null) {
                request.confirm(value)
            }
        }
    )
}

@Composable
private fun TaskFlowListColumn(
    title: String,
    tasks: List<TitledTask>,
    onHide: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                modifier = Modifier.align(Alignment.Center),
                text = title,
                style = MaterialTheme.typography.titleMedium
            )
            if (onHide != null) {
                IconButton(
                    modifier = Modifier
                        .size(28.dp)
                        .align(Alignment.CenterEnd),
                    onClick = onHide
                ) {
                    Icon(
                        modifier = Modifier.size(28.dp),
                        painter = painterResource(R.drawable.ic_arrow_drop_down_rounded),
                        contentDescription = stringResource(R.string.generic_hide)
                    )
                }
            }
        }

        val scrollState = rememberLazyListState()
        LazyColumn(
            modifier = Modifier
                .fadeEdge(state = scrollState)
                .weight(1f, fill = false),
            state = scrollState
        ) {
            items(tasks, key = { it.task.id }) { task ->
                InstallingTaskItem(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    title = task.title,
                    runningIcon = task.runningIcon,
                    task = task.task
                )
            }
        }
    }
}

@Composable
private fun InstallingTaskItem(
    modifier: Modifier = Modifier,
    title: AndroidStringText,
    @DrawableRes
    runningIcon: Int? = null,
    task: Task
) {
    val taskStage by task.stage.collectAsStateWithLifecycle()
    val taskProgress by task.progress.collectAsStateWithLifecycle()
    val taskMessage by task.message.collectAsStateWithLifecycle()
    val rateBytesPerSec by task.rateBytesPerSec.collectAsStateWithLifecycle()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val icon = when (taskStage) {
            TaskStage.PREPARING -> R.drawable.ic_schedule_outlined
            TaskStage.RUNNING -> runningIcon ?: R.drawable.ic_download
            TaskStage.COMPLETED -> R.drawable.ic_check
        }
        Icon(
            modifier = Modifier.size(24.dp),
            painter = painterResource(icon),
            contentDescription = null
        )

        Column(modifier = modifier.weight(1f)) {
            AndroidStringText(
                text = title,
                style = MaterialTheme.typography.labelLarge
            )
            if (taskStage == TaskStage.RUNNING) {
                taskMessage?.let { message ->
                    AndroidStringText(
                        modifier = Modifier.padding(top = 4.dp),
                        text = message,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                @Composable
                fun RateBytesPerSecText() {
                    rateBytesPerSec?.let { bytes ->
                        val text = remember(bytes) { "${formatFileSize(bytes)}/s" }
                        Text(
                            text = text,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (taskProgress < 0) { //负数则代表不确定
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier.weight(1f)
                        )
                        RateBytesPerSecText()
                    }
                } else {
                    val progressText = "${(taskProgress * 100).toInt()}%"

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LinearProgressIndicator(
                            progress = { taskProgress },
                            modifier = Modifier
                                .weight(1f)
                                .align(Alignment.CenterVertically)
                        )
                        RateBytesPerSecText()
                        Text(
                            text = progressText,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    }
}
