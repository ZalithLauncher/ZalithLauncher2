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

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.components.influencedByBackgroundColor
import com.movtery.zalithlauncher.ui.theme.cardTitleColor
import kotlin.math.abs
import kotlin.math.roundToInt

/** 胶囊栏总高 */
private val CabinetBarHeight = 52.dp
/** 每格基准宽（项少时整条变窄居中） */
private val CabinetItemWidth = 60.dp
/** 选中块相对胶囊的内边距，胶囊与选中块圆角同心 */
private val CabinetBarPadding = 4.dp
/** 图标与横排标签的间距 */
private val CabinetLabelGap = 6.dp
/** 图标边长 */
private val CabinetIconSize = 24.dp

/** 横排在图标右侧的标签 */
private val CabinetLabelStyle = TextStyle(
    fontSize = 13.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.SemiBold,
)

/** 只有选中的格才显示标签：选中程度过半前不可见 */
private fun cabinetLabelAlpha(t: Float): Float = ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)

private data class CabinetTab(
    val cabinet: WardrobeCabinet,
    val labelRes: Int,
    val iconOutlined: Int,
    val iconFilled: Int
)

private val CabinetTabs = listOf(
    CabinetTab(
        cabinet = WardrobeCabinet.SKIN,
        labelRes = R.string.wardrobe_cabinet_skins,
        iconOutlined = R.drawable.ic_person_outlined,
        iconFilled = R.drawable.ic_person_filled
    ),
    CabinetTab(
        cabinet = WardrobeCabinet.CAPE,
        labelRes = R.string.wardrobe_cabinet_capes,
        iconOutlined = R.drawable.ic_cape_outlined,
        iconFilled = R.drawable.ic_cape_filled
    )
)

@Composable
fun WardrobeCabinetBar(
    cabinet: WardrobeCabinet,
    onSelect: (WardrobeCabinet) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedIndex = CabinetTabs.indexOfFirst { it.cabinet == cabinet }.coerceAtLeast(0)

    // 选中块位置
    val indicatorIndex = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
        label = "cabinetIndicator"
    )
    val selectedness = remember {
        { index: Int -> (1f - abs(indicatorIndex.value - index)).coerceIn(0f, 1f) }
    }

    val density = LocalDensity.current
    val labelMeasurer = rememberTextMeasurer()
    val labels = CabinetTabs.map { stringResource(it.labelRes) }
    val labelWidths = remember(labels, density) {
        labels.map { labelMeasurer.measure(it, CabinetLabelStyle, maxLines = 1, softWrap = false).size.width }
    }

    Surface(
        modifier = modifier.height(CabinetBarHeight),
        shape = CircleShape,
        color = influencedByBackgroundColor(
            color = cardTitleColor(),
            influencedAlpha = 0.5f * (LauncherSettings.launcherBackgroundOpacity.state.toFloat() / 100f)
        ),
        shadowElevation = 4.dp
    ) {
        Layout(
            content = {
                Box(Modifier.background(MaterialTheme.colorScheme.secondaryContainer, CircleShape))
                CabinetTabs.forEachIndexed { index, tab ->
                    WardrobeCabinetCell(
                        label = labels[index],
                        iconOutlined = tab.iconOutlined,
                        iconFilled = tab.iconFilled,
                        labelWidthPx = labelWidths[index],
                        selected = selectedIndex == index,
                        selectedness = { selectedness(index) },
                        onClick = { onSelect(tab.cabinet) }
                    )
                }
            },
            modifier = Modifier.padding(CabinetBarPadding)
        ) { measurables, constraints ->
            val height = constraints.maxHeight
            val baseWidth = CabinetItemWidth.roundToPx()
            val gapWidth = CabinetLabelGap.roundToPx()
            val widths = CabinetTabs.indices.map { index ->
                baseWidth + ((labelWidths[index] + gapWidth) * selectedness(index)).roundToInt()
            }
            val cellLefts = widths.runningFold(0) { acc, width -> acc + width }
            val fraction = indicatorIndex.value.coerceIn(0f, (CabinetTabs.size - 1).toFloat())
            val from = fraction.toInt().coerceAtMost(CabinetTabs.size - 2)
            val progress = fraction - from
            val indicatorLeft = lerpFloat(cellLefts[from], cellLefts[from + 1], progress)
            val indicatorWidth = lerpFloat(widths[from], widths[from + 1], progress)

            val indicator = measurables[0].measure(Constraints.fixed(indicatorWidth, height))
            val cells = measurables.drop(1).mapIndexed { index, measurable ->
                measurable.measure(Constraints.fixed(widths[index], height))
            }
            layout(cellLefts.last(), height) {
                indicator.placeRelative(indicatorLeft, 0)
                var x = 0
                cells.forEach { placeable ->
                    placeable.placeRelative(x, 0)
                    x += placeable.width
                }
            }
        }
    }
}

@Composable
private fun WardrobeCabinetCell(
    label: String,
    iconOutlined: Int,
    iconFilled: Int,
    labelWidthPx: Int,
    selected: Boolean,
    selectedness: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val selectedColor = MaterialTheme.colorScheme.onSecondaryContainer
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .semantics { this.selected = selected }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClickLabel = label,
                role = Role.Tab,
                onClick = onClick
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(modifier = Modifier.size(CabinetIconSize), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconOutlined),
                contentDescription = null,
                tint = unselectedColor,
                modifier = Modifier.graphicsLayer { alpha = 1f - selectedness() }
            )
            Icon(
                painter = painterResource(iconFilled),
                contentDescription = null,
                tint = selectedColor,
                modifier = Modifier.graphicsLayer { alpha = selectedness() }
            )
        }
        val density = LocalDensity.current
        Spacer(Modifier.width(density.run { (CabinetLabelGap.toPx() * selectedness()).toDp() }))
        BasicText(
            text = label,
            style = CabinetLabelStyle,
            color = { lerp(unselectedColor, selectedColor, selectedness()) },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            modifier = Modifier
                .layout { measurable, _ ->
                    val placeable = measurable.measure(Constraints())
                    val width = (labelWidthPx * selectedness()).roundToInt()
                    layout(width, placeable.height) { placeable.place(0, 0) }
                }
                .graphicsLayer { alpha = cabinetLabelAlpha(selectedness()) }
        )
    }
}

private fun lerpFloat(start: Int, end: Int, fraction: Float): Int =
    start + ((end - start) * fraction).roundToInt()
