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

package com.movtery.zalithlauncher.ui.screens.content.home

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.rememberDialogMaxHeight
import com.movtery.zalithlauncher.ui.screens.content.elements.DisabledAlpha
import com.movtery.zalithlauncher.ui.screens.content.elements.VersionIconImage
import com.movtery.zalithlauncher.ui.screens.content.home.version.VersionCardDir
import com.movtery.zalithlauncher.ui.screens.content.home.version.VersionCardManager

/** 主页空白处的新增卡片菜单 */
@Composable
fun HomeAddCardMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onVersionSelected: (Version) -> Unit,
    onAddServer: () -> Unit
) {
    var showVersions by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        if (!expanded) showVersions = false
    }

    fun dismissAll() {
        showVersions = false
        onDismissRequest()
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = ::dismissAll,
        shape = MaterialTheme.shapes.large
    ) {
        Box {
            DropdownMenuItem(
                text = {
                    Text(text = stringResource(R.string.home_card_add_version))
                },
                leadingIcon = {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null
                    )
                },
                onClick = { showVersions = true }
            )

            VersionCardMenu(
                expanded = expanded && showVersions,
                onDismissRequest = { showVersions = false },
                onVersionSelected = { version ->
                    onVersionSelected(version)
                    dismissAll()
                }
            )
        }

        DropdownMenuItem(
            text = {
                Text(text = stringResource(R.string.home_card_add_server))
            },
            leadingIcon = {
                Icon(
                    modifier = Modifier.size(20.dp),
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null
                )
            },
            onClick = {
                dismissAll()
                onAddServer()
            }
        )
    }
}

@Composable
private fun VersionCardMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onVersionSelected: (Version) -> Unit
) {
    val expandedState = remember { MutableTransitionState(false) }
    expandedState.targetState = expanded
    // 退出动画播放完毕前保留 Popup
    if (!expandedState.currentState && !expandedState.targetState) return

    val isRefreshing by VersionsManager.isRefreshing.collectAsStateWithLifecycle()
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()
    val cardStates by VersionCardManager.cards.collectAsStateWithLifecycle()
    val usableVersions = remember(versions) { versions.filter { it.isValid() } }
    val existingCards = remember(cardStates) {
        cardStates.mapTo(mutableSetOf()) {
            it.record.versionName to it.record.dir
        }
    }

    val density = LocalDensity.current
    val positionProvider = remember(density) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize
            ): IntOffset {
                val margin = with(density) { 8.dp.roundToPx() }
                val maxX = (windowSize.width - popupContentSize.width - margin)
                    .coerceAtLeast(margin)
                val maxY = (windowSize.height - popupContentSize.height - margin)
                    .coerceAtLeast(margin)

                val rightX = anchorBounds.right
                val preferredX = if (rightX + popupContentSize.width <= windowSize.width - margin) {
                    rightX
                } else {
                    anchorBounds.left - popupContentSize.width
                }
                // 二级菜单左缘中心与一级选项右缘中心对齐
                val centerY = (anchorBounds.top + anchorBounds.bottom - popupContentSize.height) / 2
                return IntOffset(
                    x = preferredX.coerceIn(margin, maxX),
                    y = centerY.coerceIn(margin, maxY)
                )
            }
        }
    }

    Popup(
        onDismissRequest = onDismissRequest,
        popupPositionProvider = positionProvider,
        properties = PopupProperties(focusable = true)
    ) {
        val transition = rememberTransition(expandedState, "VersionCardMenu")
        val motionScheme = MaterialTheme.motionScheme
        val scale by transition.animateFloat(
            transitionSpec = { motionScheme.fastSpatialSpec() },
            label = "Scale"
        ) { expanded0 ->
            if (expanded0) 1f else 0.8f
        }
        val alpha by transition.animateFloat(
            transitionSpec = { motionScheme.fastEffectsSpec() },
            label = "Alpha"
        ) { expanded0 ->
            if (expanded0) 1f else 0f
        }

        Surface(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .width(240.dp)
                .heightIn(max = rememberDialogMaxHeight())
                .wrapContentHeight(),
            shape = MaterialTheme.shapes.large,
            color = MenuDefaults.containerColor,
            tonalElevation = MenuDefaults.TonalElevation,
            shadowElevation = MenuDefaults.ShadowElevation
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp)
            ) {
                when {
                    isRefreshing -> VersionMenuState {
                        CircularProgressIndicator()
                    }
                    usableVersions.isEmpty() -> VersionMenuState {
                        Text(
                            text = stringResource(R.string.versions_manage_no_versions),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    else -> usableVersions.forEach { version ->
                        val cardExists = existingCards.contains(
                            version.getVersionName() to VersionCardDir.fromGameHome(version.getGameHome())
                        )
                        DropdownMenuItem(
                            text = {
                                MarqueeText(
                                    text = version.getVersionName(),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            },
                            leadingIcon = {
                                VersionIconImage(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CardIconShape)
                                        .alpha(if (cardExists) DisabledAlpha else 1f),
                                    version = version
                                )
                            },
                            trailingIcon = if (cardExists) {
                                @Composable {
                                    Text(
                                        text = stringResource(R.string.generic_added),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            } else null,
                            enabled = !cardExists,
                            onClick = {
                                onVersionSelected(version)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionMenuState(
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
