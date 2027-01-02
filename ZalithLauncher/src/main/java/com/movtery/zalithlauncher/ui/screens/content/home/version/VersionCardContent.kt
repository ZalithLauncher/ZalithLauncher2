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

package com.movtery.zalithlauncher.ui.screens.content.home.version

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.ui.components.LittleTextLabel
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.marquee
import com.movtery.zalithlauncher.ui.screens.content.elements.VersionIconImage
import com.movtery.zalithlauncher.ui.screens.content.home.CardIconShape
import com.movtery.zalithlauncher.ui.screens.content.home.HomeCardWidth

/** 版本卡片启动回调 */
val LocalHomeCardLauncher = staticCompositionLocalOf<(Version) -> Unit> { {} }
/** 版本卡片打开版本设置屏的回调 */
val LocalHomeCardVersionSettings = staticCompositionLocalOf<(Version) -> Unit> { {} }

/** 详情文本行之间的间距 */
private val DetailItemGap = 2.dp

/**
 * 版本卡片内容
 */
@Composable
fun VersionCardContent(cardId: String, width: HomeCardWidth) {
    val states by VersionCardManager.cards.collectAsStateWithLifecycle()
    val card = remember(states, cardId) {
        states.firstOrNull { it.record.cardId == cardId }
    }
    val version = (card?.status as? VersionCardStatus.Available)?.version
    val onOpenSettings = LocalHomeCardVersionSettings.current

    //点按手势不持有指针事件，版本实例在回调触发时读取即时值
    val currentVersion by rememberUpdatedState(version)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .homeCardTap { currentVersion?.let(onOpenSettings) }
            .padding(12.dp)
    ) {
        if (width <= HomeCardWidth.SMALL) {
            TallContent(card = card, version = version)
        } else {
            RowContent(
                card = card,
                version = version,
                wide = width >= HomeCardWidth.LARGE
            )
        }
    }
}

private fun Modifier.homeCardTap(onTap: () -> Unit): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.isConsumed) return@awaitEachGesture
        val startPosition = down.position
        val slopPx = viewConfiguration.touchSlop
        val longPressMillis = viewConfiguration.longPressTimeoutMillis
        val tapped = withTimeoutOrNull(longPressMillis) {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                if ((change.position - startPosition).getDistance() > slopPx) {
                    return@withTimeoutOrNull false
                }
                if (!change.pressed) return@withTimeoutOrNull true
            }
            @Suppress("UNREACHABLE_CODE") false
        } ?: false
        if (tapped) onTap()
    }
}

/**
 * 纵向布局
 */
@Composable
private fun TallContent(
    card: VersionCardState?,
    version: Version?
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            VersionIconImage(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CardIconShape),
                version = version
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(DetailItemGap)
            ) {
                CardNameText(card = card, version = version)
                if (version != null) InfoRow(version = version)
                when (card?.status) {
                    is VersionCardStatus.Deleted -> StatusPlaceholder(
                        text = stringResource(R.string.home_version_card_deleted)
                    )
                    is VersionCardStatus.Inaccessible -> StatusPlaceholder(
                        text = stringResource(R.string.home_version_card_inaccessible)
                    )
                    else -> Unit
                }
            }
        }
        //按钮区占用固有高度，上方文本区加权，不会被挤压
        if (version != null) {
            CompactLaunchButton(
                version = version,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            )
        }
    }
}

/** 版本信息 */
@Composable
private fun InfoRow(version: Version) {
    val versionInfo = version.getVersionInfo()
    Row(
        modifier = Modifier
            .alpha(0.7f)
            .marquee(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = versionInfo?.minecraftVersion ?: "",
            style = MaterialTheme.typography.labelSmall
        )
        versionInfo?.loaderInfos?.forEach { loaderInfo ->
            Text(
                text = loaderInfo.loader.displayName,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                text = loaderInfo.version,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/** 版本名称 */
@Composable
private fun CardNameText(
    modifier: Modifier = Modifier,
    card: VersionCardState?,
    version: Version?
) {
    card?.record?.versionName?.let { name ->
        MarqueeText(
            modifier = modifier.let { if (version == null) it.alpha(0.55f) else it },
            text = name,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/**
 * 横排布局
 * @param wide 宽度充裕，显示版本描述与带文字的启动按钮
 */
@Composable
private fun RowContent(
    card: VersionCardState?,
    version: Version?,
    wide: Boolean
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VersionIconImage(
            modifier = Modifier
                .size(if (wide) 44.dp else 36.dp)
                .clip(CardIconShape),
            version = version
        )
        CardTexts(
            modifier = Modifier.weight(1f),
            card = card,
            version = version,
            showSummary = wide
        )
        if (version != null) {
            if (wide) {
                TextLaunchButton(version)
            } else {
                IconLaunchButton(version)
            }
        }
    }
}

/** 卡片文本区 */
@Composable
private fun CardTexts(
    modifier: Modifier = Modifier,
    card: VersionCardState?,
    version: Version?,
    showSummary: Boolean
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(DetailItemGap)
    ) {
        CardNameText(card = card, version = version)

        when (val status = card?.status) {
            is VersionCardStatus.Available -> {
                //版本详细信息
                val versionInfo = status.version.getVersionInfo()
                FlowRow(
                    modifier = Modifier.alpha(0.7f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(DetailItemGap)
                ) {
                    Text(
                        text = versionInfo?.minecraftVersion ?: "",
                        style = MaterialTheme.typography.labelSmall
                    )
                    versionInfo?.loaderInfos?.forEach { loaderInfo ->
                        Text(
                            text = loaderInfo.loader.displayName,
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = loaderInfo.version,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
                //版本描述
                if (showSummary && status.version.isSummaryValid()) {
                    Text(
                        text = status.version.getVersionSummary(),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            //占位状态标签不受尺寸门槛限制，任何形态都需要提示原因
            is VersionCardStatus.Deleted -> StatusPlaceholder(
                text = stringResource(R.string.home_version_card_deleted)
            )
            is VersionCardStatus.Inaccessible -> StatusPlaceholder(
                text = stringResource(R.string.home_version_card_inaccessible)
            )
            null, VersionCardStatus.Loading -> Unit
        }
    }
}

/** 带文字的启动按钮 */
@Composable
private fun TextLaunchButton(version: Version, modifier: Modifier = Modifier) {
    val onLaunch = LocalHomeCardLauncher.current
    Button(onClick = { onLaunch(version) }, modifier = modifier) {
        Icon(
            modifier = Modifier.size(16.dp),
            painter = painterResource(R.drawable.ic_play_arrow_filled),
            contentDescription = null
        )
        Text(
            modifier = Modifier.padding(start = 6.dp),
            text = stringResource(R.string.main_launch_game)
        )
    }
}

/** 通栏紧凑启动按钮 */
@Composable
private fun CompactLaunchButton(version: Version, modifier: Modifier = Modifier) {
    val onLaunch = LocalHomeCardLauncher.current
    Button(
        onClick = { onLaunch(version) },
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Icon(
            modifier = Modifier.size(14.dp),
            painter = painterResource(R.drawable.ic_play_arrow_filled),
            contentDescription = null
        )
        Text(
            modifier = Modifier.padding(start = 4.dp),
            text = stringResource(R.string.main_launch_game),
            style = MaterialTheme.typography.labelSmall
        )
    }
}

/** 仅图标的圆形启动按钮 */
@Composable
private fun IconLaunchButton(version: Version, modifier: Modifier = Modifier) {
    val onLaunch = LocalHomeCardLauncher.current
    Button(
        onClick = { onLaunch(version) },
        modifier = modifier,
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Icon(
            modifier = Modifier.size(14.dp),
            painter = painterResource(R.drawable.ic_play_arrow_filled),
            contentDescription = stringResource(R.string.main_launch_game)
        )
    }
}

@Composable
private fun StatusPlaceholder(text: String) {
    LittleTextLabel(
        text = text,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        textStyle = MaterialTheme.typography.labelSmall
    )
}
