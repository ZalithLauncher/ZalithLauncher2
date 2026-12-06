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

package com.movtery.zalithlauncher.ui.screens.content.download.addon.favorites

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.download.addon.favorites.FavoriteEntry
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformClasses
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformFilterCode
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.components.MarqueeText
import com.movtery.zalithlauncher.ui.components.ScalingIconButton
import com.movtery.zalithlauncher.ui.components.marquee
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.AddonIcon
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.FavoriteToggleLabel
import com.movtery.zalithlauncher.ui.screens.content.download.addon.elements.ProjectTitleHead
import com.movtery.zalithlauncher.ui.screens.content.elements.backgroundGlass
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.utils.animation.getAnimateTween
import com.movtery.zalithlauncher.utils.formatNumberByLocale

/**
 * 收藏项目条目
 *
 * 远端项目不可用时整卡减淡并展示失效标识，点击不再生效，仍可取消收藏
 * @param onQuickDownload 快捷下载，null 或项目失效时不展示快捷下载入口
 */
@Composable
fun FavoriteProjectLayout(
    entry: FavoriteEntry,
    onClick: () -> Unit,
    onUnfavorite: () -> Unit,
    modifier: Modifier = Modifier,
    onQuickDownload: (() -> Unit)? = null,
    shape: Shape = MaterialTheme.shapes.large,
    influencedByBackground: Boolean = true,
    color: Color = cardColor(influencedByBackground),
    contentColor: Color = onCardColor(),
    blur: Int = LauncherSettings.backgroundBlur.state
) {
    val context = LocalContext.current
    val project = entry.project
    val remote = entry.remote
    val invalid = entry.invalid
    val classes = remote?.platformClasses(project.classes) ?: project.classes

    val title = remote?.platformTitle() ?: project.title
    val description = remote?.platformSummary() ?: project.description
    val authors = (remote?.platformAuthors() ?: project.authors)
    val iconUrl = remote?.platformIconUrl() ?: project.iconUrl
    val downloads = remote?.platformDownloadCount()
    val modloaders = remote?.platformModLoaders()
    val categories: List<PlatformFilterCode>? = remote?.platformCategories(classes)
    val followsCount = remote?.platformFollows()

    val scale = remember { Animatable(initialValue = 0.95f) }
    LaunchedEffect(Unit) {
        scale.animateTo(targetValue = 1f, animationSpec = getAnimateTween())
    }

    Surface(
        modifier = modifier.graphicsLayer(scaleY = scale.value, scaleX = scale.value),
        shape = shape,
        color = color,
        contentColor = contentColor,
        onClick = onClick.takeIf { !invalid } ?: {}
    ) {
        Row(
            modifier = Modifier
                .backgroundGlass(blur, color, influencedByBackground)
                .padding(all = 8.dp)
                .height(IntrinsicSize.Min)
                .alpha(if (invalid) 0.5f else 1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AddonIcon(
                modifier = Modifier
                    .clip(shape = RoundedCornerShape(10.dp))
                    .align(Alignment.CenterVertically),
                size = 72.dp,
                iconUrl = iconUrl
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ProjectTitleHead(
                    platform = entry.platform,
                    title = title,
                    classes = classes,
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            //取消收藏
                            FavoriteToggleLabel(
                                isFavorite = true,
                                onClick = onUnfavorite
                            )

                            if (authors == null && downloads == null && followsCount == null) {
                                Spacer(
                                    modifier = Modifier
                                        .height(14.dp)
                                        .weight(1f)
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .alpha(0.7f)
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    // 作者
                                    authors?.let {
                                        Row(
                                            modifier = Modifier.weight(1f, fill = false),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                modifier = Modifier.size(14.dp),
                                                painter = painterResource(R.drawable.ic_person_filled),
                                                contentDescription = null
                                            )
                                            MarqueeText(
                                                text = it.joinToString(", "),
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    }

                                    // 下载量
                                    downloads?.let {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                modifier = Modifier.size(14.dp),
                                                painter = painterResource(R.drawable.ic_download_2_filled),
                                                contentDescription = null
                                            )
                                            Text(
                                                text = formatNumberByLocale(context, it),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }

                                    // 收藏数量（Modrinth）
                                    followsCount?.let {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                modifier = Modifier.size(14.dp),
                                                painter = painterResource(R.drawable.ic_star_filled),
                                                contentDescription = null
                                            )
                                            Text(
                                                text = formatNumberByLocale(context, it),
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        //描述
                        Text(
                            text = description,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            //标签栏
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .marquee()
                                    .alpha(0.7f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                modloaders?.forEach { modloader ->
                                    Text(
                                        text = modloader.getDisplayName(),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                categories?.forEach { category ->
                                    Text(
                                        text = stringResource(category.getDisplayName()),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }

                            //失效标识
                            if (invalid) {
                                UnavailableIdentifier()
                            }
                        }
                    }

                    //快捷下载
                    if (!invalid && classes != PlatformClasses.MOD_PACK) {
                        onQuickDownload?.let { handler ->
                            ScalingIconButton(
                                modifier = Modifier
                                    .align(Alignment.Bottom)
                                    .padding(top = 4.dp, bottom = 2.dp),
                                onClick = handler,
                                size = 32.dp
                            ) {
                                Icon(
                                    modifier = Modifier.size(20.dp),
                                    painter = painterResource(R.drawable.ic_download),
                                    contentDescription = stringResource(R.string.download_addon_quick_download)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 失效标识元素，远端项目已不可用时展示
 */
@Composable
private fun UnavailableIdentifier(
    modifier: Modifier = Modifier
) {
    val text = stringResource(R.string.favorites_item_unavailable)

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                modifier = Modifier.size(12.dp),
                painter = painterResource(R.drawable.ic_block_outlined),
                contentDescription = text
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
            )
        }
    }
}
