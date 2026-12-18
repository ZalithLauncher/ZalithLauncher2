/*
 * Plag Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Plag Launcher contributors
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

package com.movtery.zalithlauncher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.ui.screens.content.elements.CategoryItem
import com.movtery.zalithlauncher.ui.theme.LocalPlagPalette
import com.movtery.zalithlauncher.ui.theme.plagButtonSurface
import com.movtery.zalithlauncher.ui.theme.tokitoPanel

/**
 * Plag Launcher: the bar of tabs at the BOTTOM of a screen that has sections (Download: Versions, Mods, Textures,
 * Modpacks, Shaders...; Settings; Version settings). It used to be a column on the left side of the screen.
 * The bar scrolls sideways when the tabs do not fit.
 *
 * @param isSelected whether the tab is the open one
 * @param onSelect called when a tab is tapped
 */
@Composable
fun TokitoBottomTabs(
    items: List<CategoryItem>,
    isSelected: (CategoryItem) -> Boolean,
    onSelect: (CategoryItem) -> Unit,
    modifier: Modifier = Modifier,
    gridColumns: Int = 1
) {
    val style = AllSettings.launcherStyle.state
    val scroll = rememberScrollState()

    if (gridColumns > 1) {
        Column(
            modifier = modifier
                .then(
                    if (style.isFloating) {
                        Modifier.tokitoPanel(
                            shape = RoundedCornerShape(style.panelCornerDp.dp),
                            tint = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    } else {
                        Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)
                    }
                )
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.chunked(gridColumns.coerceAtLeast(1)).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowItems.forEach { item ->
                        BottomTab(
                            item = item,
                            selected = isSelected(item),
                            onClick = { onSelect(item) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat((gridColumns - rowItems.size).coerceAtLeast(0)) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    } else {
        Row(
            modifier = modifier
                .then(
                    if (style.isFloating) {
                        Modifier.tokitoPanel(
                            shape = RoundedCornerShape(style.panelCornerDp.dp),
                            tint = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    } else {
                        Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)
                    }
                )
                .horizontalScroll(scroll)
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                if (item.division) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .width(1.dp)
                            .height(30.dp)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f))
                    )
                }
                BottomTab(
                    item = item,
                    selected = isSelected(item),
                    onClick = { onSelect(item) }
                )
            }
        }
    }
}

@Composable
private fun BottomTab(
    item: CategoryItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface
    val containerColor = animateColorAsState(
        targetValue = if (selected) accent else Color.Transparent,
        animationSpec = tween(durationMillis = 160),
        label = "download_tab_container"
    ).value
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else onSurface
    val outline = onSurface.copy(alpha = 0.72f)
    val shape = MaterialTheme.shapes.small
    val hasPalette = LocalPlagPalette.current != null
    val tabSurface = if (hasPalette) {
        Modifier.plagButtonSurface(shape = shape, selected = selected)
    } else {
        Modifier.background(containerColor, shape).then(
            if (selected) Modifier else Modifier.border(1.dp, outline, shape)
        )
    }

    Column(
        modifier = modifier
            .widthIn(min = 64.dp, max = 104.dp)
            .clip(shape)
            .then(tabSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        //the icon of the item takes the color of the tab (selected or not)
        CompositionLocalProvider(LocalContentColor provides content) {
            item.icon()
        }
        Text(
            text = stringResource(item.textRes),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            color = content,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
