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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.coroutine.TaskSystem
import com.movtery.zalithlauncher.game.path.getVersionsHome
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.SimpleEditDialog
import com.movtery.zalithlauncher.ui.components.marquee
import com.movtery.zalithlauncher.utils.file.InvalidFilenameException
import com.movtery.zalithlauncher.utils.file.checkFilenameValidity
import com.movtery.zalithlauncher.utils.file.formatFileSize
import com.movtery.zalithlauncher.utils.formatDate
import java.io.File
import java.util.*
import org.apache.commons.io.FileUtils

@Composable
fun BaseFileItem(
    file: File,
    modifier: Modifier = Modifier,
    suffix: (@Composable RowScope.() -> Unit)? = null
) {
    if (!file.exists()) throw IllegalArgumentException("File is not exists!")

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            modifier = Modifier.size(24.dp).align(Alignment.CenterVertically),
            painter = painterResource(
                if (file.isDirectory) {
                    R.drawable.ic_folder_outlined
                } else {
                    R.drawable.ic_description_outlined
                }
            ),
            contentDescription = null
        )
        Column(
            modifier = Modifier
                .weight(1f)
        ) {
            MarqueeText(
                text = file.name,
                style = MaterialTheme.typography.labelMedium
            )
            Row(
                modifier = Modifier.marquee(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val date = Date(file.lastModified())
                Text(
                    modifier = Modifier.alpha(0.7f),
                    text = formatDate(
                        date = date,
                        pattern = stringResource(R.string.date_format)
                    ),
                    style = MaterialTheme.typography.labelSmall
                )
                if (file.isFile) {
                    Text(
                        text = formatFileSize(FileUtils.sizeOf(file)),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        suffix?.invoke(this@Row)
    }
}

@Composable
fun CreateNewDirDialog(
    onDismissRequest: () -> Unit = {},
    createDir: (name: String) -> Unit = {}
) {
    var value by remember { mutableStateOf("") }

    val filenameInvalidMessage = key(value) {
        isFilenameInvalid(value)
    }
    val isError = value.isEmpty() || filenameInvalidMessage != null

    SimpleEditDialog(
        title = stringResource(R.string.files_create_dir),
        value = value,
        onValueChange = { value = it },
        isError = isError,
        supportingText = {
            when {
                value.isEmpty() -> Text(text = stringResource(R.string.generic_cannot_empty))
                filenameInvalidMessage != null -> Text(text = filenameInvalidMessage)
            }
        },
        singleLine = true,
        onDismissRequest = onDismissRequest,
        onConfirm = { if (!isError) createDir(value) }
    )
}

@Composable
fun isFilenameInvalid(
    str: String
): String? {
    return try {
        checkFilenameValidity(str)
        null
    } catch (e: InvalidFilenameException) {
        e.getInvalidSummary()
    }
}

@Composable
fun InvalidFilenameException.getInvalidSummary(): String = when {
    containsIllegalCharacters() -> stringResource(R.string.generic_input_invalid_character, illegalCharacters)
    isInvalidLength -> stringResource(R.string.file_invalid_length, invalidLength, 255)
    isLeadingOrTrailingSpace -> stringResource(R.string.file_invalid_leading_or_trailing_space)
    else -> ""
}

/**
 * [getInvalidSummary] 的非 Composable 变体
 */
fun InvalidFilenameException.getInvalidSummaryText(): AndroidStringText = when {
    containsIllegalCharacters() -> androidText(R.string.generic_input_invalid_character, illegalCharacters)
    isInvalidLength -> androidText(R.string.file_invalid_length, invalidLength, 255)
    isLeadingOrTrailingSpace -> androidText(R.string.file_invalid_leading_or_trailing_space)
    else -> androidText("")
}

/**
 * 校验新版本名称是否合法，可在非 Composable 环境使用：
 * 非空、文件名合法、不与已有版本重名、不占用正在安装的目标版本名称
 * @return 名称非法时返回对应的错误文本，合法时返回 null
 */
fun getVersionNameInvalidText(name: String): AndroidStringText? {
    if (name.isEmpty()) return androidText(R.string.generic_cannot_empty)
    try {
        checkFilenameValidity(name)
    } catch (e: InvalidFilenameException) {
        return e.getInvalidSummaryText()
    }
    if (VersionsManager.isVersionExists(name, true)) {
        return androidText(R.string.versions_manage_install_exists)
    }
    // 名称被当前正在进行的安装任务占用
    if (TaskSystem.isInstallingTarget(File(getVersionsHome()), name)) {
        return androidText(R.string.versions_manage_install_target_occupied)
    }
    return null
}