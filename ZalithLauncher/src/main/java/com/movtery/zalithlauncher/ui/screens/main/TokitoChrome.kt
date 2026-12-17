/*
 * Tokito Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Tokito Launcher contributors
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

package com.movtery.zalithlauncher.ui.screens.main

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.tokito.Brand
import com.movtery.zalithlauncher.BuildKeys
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.androidText
import com.movtery.zalithlauncher.ui.screens.BackStackNavKey
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.elements.ProfileAvatar
import com.movtery.zalithlauncher.ui.screens.content.elements.VersionIconImage
import com.movtery.zalithlauncher.ui.theme.tokitoPanel
import com.movtery.zalithlauncher.ui.theme.plagButtonSurface

/**
 * Places of the Plag side rail. The folder and the jar are actions (they open the file manager of the launcher and
 * run a .jar), not screens, so they are never the "selected" item.
 */
internal enum class TokitoDestination {
    HOME,
    DOWNLOAD,
    VERSIONS,
    FOLDER,
    SETTINGS,
    IMPORT_JAR
}

/** Which rail item matches the screen that is open right now (null when none does) */
internal fun tokitoDestinationOf(key: TitledNavKey?): TokitoDestination? {
    if (key == null || key is NormalNavKey.LauncherMain) return TokitoDestination.HOME
    if (key is NormalNavKey.VersionsManager || key is NestedNavKey.VersionSettings) return TokitoDestination.VERSIONS
    //Versions, Mods, Textures, Modpacks and Shaders are tabs at the bottom of the Download screen
    if (key is NestedNavKey.Download) return TokitoDestination.DOWNLOAD
    if (key is NestedNavKey.Settings) return TokitoDestination.SETTINGS
    return null
}

/**
 * Plag side rail: only the buttons, always starting at the top of the screen: Início, Baixar, Versão, Pasta, Ajustes
 * and Importar Jar. The icon, the name and the version of the launcher moved to the dock at the bottom of the screen.
 */
@Composable
internal fun TokitoSideRail(
    selected: TokitoDestination?,
    modifier: Modifier = Modifier,
    onSelect: (TokitoDestination) -> Unit
) {
    val style = AllSettings.launcherStyle.state

    Column(
        modifier = modifier
            .then(
                if (style.isFloating) {
                    //Liquid Glass, Transparent, Neon and Minecraft: the rail floats as its own panel
                    Modifier.tokitoPanel(
                        shape = RoundedCornerShape(style.panelCornerDp.dp),
                        tint = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                } else {
                    Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)
                }
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        TokitoDestination.entries.forEach { destination ->
            TokitoRailEntry(
                destination = destination,
                selected = selected,
                onSelect = onSelect
            )
        }
    }
}

@Composable
private fun TokitoRailEntry(
    destination: TokitoDestination,
    selected: TokitoDestination?,
    onSelect: (TokitoDestination) -> Unit
) {
    val iconRes = when (destination) {
        TokitoDestination.HOME -> R.drawable.ic_home_filled
        TokitoDestination.DOWNLOAD -> R.drawable.ic_download_2_filled
        TokitoDestination.VERSIONS -> R.drawable.ic_sports_esports_filled
        TokitoDestination.FOLDER -> R.drawable.ic_folder_filled
        TokitoDestination.SETTINGS -> R.drawable.ic_settings_filled
        TokitoDestination.IMPORT_JAR -> R.drawable.ic_java
    }
    val labelRes = when (destination) {
        TokitoDestination.HOME -> R.string.tokito_rail_home
        TokitoDestination.DOWNLOAD -> R.string.tokito_rail_download
        TokitoDestination.VERSIONS -> R.string.tokito_rail_versions
        TokitoDestination.FOLDER -> R.string.tokito_rail_folder
        TokitoDestination.SETTINGS -> R.string.tokito_rail_settings
        TokitoDestination.IMPORT_JAR -> R.string.tokito_rail_import_jar
    }

    val isSelected = destination == selected
    val accent = MaterialTheme.colorScheme.primary
    val contentColor = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant
    val shape = MaterialTheme.shapes.small

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isSelected) accent.copy(alpha = 0.18f) else Color.Transparent)
            .plagButtonSurface(shape)
            .clickable { onSelect(destination) }
            .padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Icon(
            modifier = Modifier.size(22.dp),
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor
        )
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TokitoPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .plagButtonSurface(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content
    )
}

/**
 * Plag dock: the bar at the BOTTOM of the screen. On the left it has the icon, the name and the version of the
 * launcher (they used to be on the top); then the title of the open screen, the quick buttons, the selector of the
 * Minecraft version and the selector of the account.
 */
@Composable
internal fun TokitoBottomDock(
    mainScreenKey: TitledNavKey?,
    inLauncherScreen: Boolean,
    taskRunning: Boolean,
    isTasksExpanded: Boolean,
    modifier: Modifier = Modifier,
    onScreenBack: () -> Unit,
    onHome: () -> Unit,
    toAccountScreen: () -> Unit,
    toVersionsScreen: () -> Unit,
    toMultiplayerScreen: () -> Unit,
    changeExpandedState: () -> Unit,
) {
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    val version by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val inMultiplayerScreen = mainScreenKey is NormalNavKey.Multiplayer
    val style = AllSettings.launcherStyle.state

    Row(
        modifier = modifier
            .then(
                if (style.isFloating) {
                    Modifier.tokitoPanel(
                        shape = RoundedCornerShape(style.panelCornerDp.dp),
                        tint = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(visible = !inLauncherScreen) {
            IconButton(
                modifier = Modifier.plagButtonSurface(CircleShape),
                onClick = {
                    if (!inLauncherScreen) {
                        //only allowed to go back when not on the home screen
                        backDispatcher?.onBackPressed() ?: run {
                            onScreenBack()
                        }
                    }
                }
            ) {
                Icon(
                    modifier = Modifier.size(24.dp),
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.generic_back)
                )
            }
        }

        //the launcher: icon, name and version
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(PlagCorners.of(12.dp)))
                .clickable(onClick = onHome)
                .padding(end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(PlagCorners.of(12.dp))),
                painter = painterResource(R.drawable.tokito_logo),
                contentDescription = BuildKeys.LAUNCHER_NAME
            )
            Column(verticalArrangement = Arrangement.Center) {
                Text(
                    text = BuildKeys.LAUNCHER_NAME.uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF7A1820), Color(0xFF174D38), Color(0xFF0B3029))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = Brand.versionLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }

        //title of the open screen (settings, downloads...)
        if (!inLauncherScreen) {
            val parentRes = mainScreenKey?.title
            val childRes = (mainScreenKey as? BackStackNavKey<*>)?.currentKey?.title

            Crossfade(
                modifier = Modifier.weight(1f, fill = false),
                targetState = parentRes to childRes
            ) { (parent, child) ->
                if (parent != null) {
                    val titleText = if (child != null) {
                        androidText(parent, androidText(" - "), child)
                    } else {
                        parent
                    }

                    AndroidStringText(
                        text = titleText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        softWrap = false,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        AnimatedVisibility(
            visible = !(isTasksExpanded || taskRunning),
            enter = slideInVertically(
                initialOffsetY = { 50 }
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { 50 }
            ) + fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .clip(shape = MaterialTheme.shapes.large)
                    .clickable { changeExpandedState() }
                    .padding(all = 8.dp)
                    .width(100.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LinearProgressIndicator(modifier = Modifier.weight(1f))
                Icon(
                    modifier = Modifier.size(22.dp),
                    painter = painterResource(R.drawable.ic_assignment_filled),
                    contentDescription = stringResource(R.string.main_task_menu)
                )
            }
        }

        //version selector (the Minecraft version that is selected)
        TokitoPill(onClick = toVersionsScreen) {
            VersionIconImage(
                version = version,
                modifier = Modifier.size(20.dp)
            )
            Text(
                modifier = Modifier.widthIn(max = 110.dp),
                text = version?.getVersionName() ?: stringResource(R.string.versions_manage_no_versions),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                modifier = Modifier.size(20.dp),
                painter = painterResource(R.drawable.ic_arrow_drop_down_rounded),
                contentDescription = null
            )
        }

        //account selector
        TokitoPill(onClick = toAccountScreen) {
            val currentAccount = account
            if (currentAccount != null) {
                ProfileAvatar(
                    account = currentAccount,
                    avatarSize = 24.dp
                )
            } else {
                Icon(
                    modifier = Modifier.size(20.dp),
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null
                )
            }
            Text(
                modifier = Modifier.widthIn(max = 90.dp),
                text = currentAccount?.username ?: stringResource(R.string.account_add_new_account),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                modifier = Modifier.size(20.dp),
                painter = painterResource(R.drawable.ic_arrow_drop_down_rounded),
                contentDescription = null
            )
        }

        IconButton(
            onClick = {
                if (!inMultiplayerScreen) toMultiplayerScreen()
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_group_filled),
                contentDescription = stringResource(R.string.terracotta),
                tint = if (inMultiplayerScreen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
