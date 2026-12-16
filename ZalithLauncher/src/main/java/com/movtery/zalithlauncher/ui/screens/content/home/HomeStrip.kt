/*
 * Tokito Launcher
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com>, the Tokito Launcher creators and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.content.home

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.DialogProperties
import com.movtery.zalithlauncher.ui.components.TokitoNucleoDialog
import com.movtery.zalithlauncher.ui.components.TokitoStatsDialog
import com.movtery.zalithlauncher.ui.components.music.TokitoMusicDialog
import com.movtery.zalithlauncher.ui.components.pixel.DialogSurface
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.ui.components.pixel.PixelAwareDialog as Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.account.isTokiAuthAccount
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.TokitoInstalledPack
import com.movtery.zalithlauncher.tokito.TokitoLinks
import com.movtery.zalithlauncher.tokito.TokitoNotices
import com.movtery.zalithlauncher.tokito.TokitoPackInfo
import com.movtery.zalithlauncher.tokito.TokitoSystemInfo
import com.movtery.zalithlauncher.tokito.TokitoUpdates
import com.movtery.zalithlauncher.ui.components.OptimizationDialog
import com.movtery.zalithlauncher.ui.components.TokiAuthPasswordDialog
import com.movtery.zalithlauncher.ui.components.TokitoEntry
import com.movtery.zalithlauncher.ui.components.TokitoNoticesDialog
import com.movtery.zalithlauncher.ui.components.TokitoSkinsDialog
import com.movtery.zalithlauncher.ui.components.TokitoStreamDialog
import com.movtery.zalithlauncher.ui.components.TokitoUpdatesDialog
import com.movtery.zalithlauncher.ui.components.TokitoWhatsNewDialog
import com.movtery.zalithlauncher.ui.components.chat.TokitoChatDialog
import com.movtery.zalithlauncher.ui.components.chat.rememberTokitoChatUnread
import com.movtery.zalithlauncher.ui.theme.tokitoPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Which window of the strip is open */
private enum class StripDialog { NOTICES, UPDATES, STREAM, SKINS, NEWS, MUSIC, STATS, NUCLEO, TOKIAUTH, CHAT, ABOUT }

/** One tile of the strip */
private class StripTile(
    val key: String,
    val iconRes: Int,
    val label: String,
    val onClick: () -> Unit,
    /** A number in the corner (0: none) */
    val badge: Int = 0,
    /** A small dot in the corner, when there is something new but no number */
    val dot: Boolean = false,
    /** The tile is lit (a mode is on, there is something to do) */
    val highlight: Boolean = false
)

private val TileWidth = 88.dp
private val TileHeight = 66.dp

/**
 * Tokito Launcher: the "Principais coisas" (main things) strip, at the top of the home screen.
 *
 * It is one row of tiles that the player drags sideways (to the right side, where the other tiles are). The first
 * tiles are what needs attention: the notices of the creators ("Avisos") and the modpacks that got a new version
 * ("Modpacks atualizados", with the number in the corner), so updating is one tap away. After them come the library
 * (mods, textures, modpacks, shaders, worlds), the modes, the skins, the Mini Wallpaper and the news, in the order that
 * the player chose, and then the stream panel, the chat, Discord, the old grid of cards and the notice of the license.
 *
 * The tiles are grouped in categories: notices and updates, library, game and looks, live and friends, account and
 * more. Every category has its name above its tiles and a divider between it and the next one, so they are clearly
 * separated while the whole strip still moves sideways with one finger.
 *
 * @param onOpenLibrary opens a category of the download screen
 * @param onOpenModpackPage opens the page of a modpack of Modrinth, where it can be installed again (updated)
 * @param onOpenWallpaperSettings opens the settings of the Mini Wallpaper
 * @param onOpenAllCards opens the old grid of cards (the versions and the servers of the player)
 * @param onCustomize opens the window where the player chooses what is shown and in which order
 */
@Composable
fun HomeMainStrip(
    onOpenLibrary: (HomeLibraryCategory) -> Unit,
    onOpenModpackPage: (TokitoPackInfo) -> Unit,
    onOpenWallpaperSettings: () -> Unit,
    onOpenAllCards: () -> Unit,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier
) {
    val openLink = LocalHomeLinkOpener.current
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()
    val updates by TokitoUpdates.state.collectAsStateWithLifecycle()
    val latestNotice by TokitoNotices.latest.collectAsStateWithLifecycle()
    val chatUnread by rememberTokitoChatUnread()
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()
    val savedItems = AllSettings.tokitoMainItems.state
    val entries = remember(savedItems) { HomeMainItems.resolve(savedItems) }
    val lastSeenNotice = AllSettings.tokitoLastNoticeId.state

    var dialog by remember { mutableStateOf<StripDialog?>(null) }

    val installed = remember(versions) {
        versions.map { TokitoInstalledPack(name = it.getVersionName(), dir = it.getVersionPath()) }
    }
    //looks for the new versions of the modpacks of the player (once an hour, after the entry screen)
    LaunchedEffect(installed) {
        TokitoEntry.finished.first { it }
        TokitoUpdates.refresh(installed)
    }
    //Plag Launcher: asks the graphics driver for the name of the GPU once (the loading screen of the game shows it)
    LaunchedEffect(Unit) {
        TokitoEntry.finished.first { it }
        withContext(Dispatchers.IO) { TokitoSystemInfo.cacheGpu() }
    }

    val tiles = buildList {
        entries.forEach { entry ->
            if (!entry.visible) return@forEach
            when (entry.item) {
                HomeMainItem.NOTICES -> add(
                    StripTile(
                        key = "notices",
                        iconRes = R.drawable.ic_chat_info,
                        label = stringResource(R.string.home_notices),
                        onClick = { dialog = StripDialog.NOTICES },
                        dot = latestNotice?.let { it.id > lastSeenNotice } == true,
                        highlight = latestNotice?.let { it.id > lastSeenNotice } == true
                    )
                )

                HomeMainItem.UPDATES -> add(
                    StripTile(
                        key = "updates",
                        iconRes = R.drawable.ic_update,
                        label = stringResource(R.string.home_modpacks_updated),
                        onClick = { dialog = StripDialog.UPDATES },
                        badge = updates.updateCount,
                        highlight = updates.updateCount > 0
                    )
                )

                HomeMainItem.LIBRARY -> {
                    add(libraryTile("lib_mods", R.drawable.ic_extension_outlined, stringResource(R.string.tokito_rail_mods)) { onOpenLibrary(HomeLibraryCategory.MODS) })
                    add(libraryTile("lib_textures", R.drawable.ic_format_paint_outlined, stringResource(R.string.tokito_rail_textures)) { onOpenLibrary(HomeLibraryCategory.RESOURCE_PACKS) })
                    add(libraryTile("lib_modpacks", R.drawable.ic_package_2_outlined, stringResource(R.string.tokito_rail_modpacks)) { onOpenLibrary(HomeLibraryCategory.MODPACKS) })
                    add(libraryTile("lib_shaders", R.drawable.ic_lightbulb, stringResource(R.string.tokito_lib_shaders)) { onOpenLibrary(HomeLibraryCategory.SHADERS) })
                    add(libraryTile("lib_worlds", R.drawable.ic_public, stringResource(R.string.tokito_lib_worlds)) { onOpenLibrary(HomeLibraryCategory.WORLDS) })
                }

                HomeMainItem.SKINS -> add(
                    StripTile(
                        key = "skins",
                        iconRes = R.drawable.ic_checkroom,
                        label = stringResource(R.string.tokito_main_item_skins),
                        onClick = { dialog = StripDialog.SKINS }
                    )
                )

                //"Pop-ups" became the Mini Wallpaper: one still photo near the middle of the home screen
                HomeMainItem.POPUPS -> add(
                    StripTile(
                        key = "wallpaper",
                        iconRes = R.drawable.ic_photo_library_outlined,
                        label = stringResource(R.string.tokito_main_item_popups),
                        onClick = onOpenWallpaperSettings
                    )
                )

                HomeMainItem.NEWS -> add(
                    StripTile(
                        key = "news",
                        iconRes = R.drawable.ic_info_outlined,
                        label = stringResource(R.string.tokito_main_item_news),
                        onClick = { dialog = StripDialog.NEWS }
                    )
                )

                HomeMainItem.MUSIC -> add(
                    StripTile(
                        key = "music",
                        iconRes = R.drawable.ic_tk_music_note,
                        label = stringResource(R.string.tokito_main_item_music),
                        onClick = { dialog = StripDialog.MUSIC }
                    )
                )

                HomeMainItem.STATS -> add(
                    StripTile(
                        key = "stats",
                        iconRes = R.drawable.ic_tk_speed,
                        label = stringResource(R.string.tokito_main_item_stats),
                        onClick = { dialog = StripDialog.STATS }
                    )
                )

                HomeMainItem.NUCLEO -> add(
                    StripTile(
                        key = "nucleo",
                        iconRes = R.drawable.ic_dashboard_filled,
                        label = stringResource(R.string.tokito_main_item_nucleo),
                        onClick = { dialog = StripDialog.NUCLEO }
                    )
                )

                HomeMainItem.STREAM -> add(
                    StripTile(
                        key = "stream",
                        iconRes = R.drawable.ic_video_settings,
                        label = stringResource(R.string.home_stream),
                        onClick = { dialog = StripDialog.STREAM }
                    )
                )

                HomeMainItem.CHAT -> add(
                    StripTile(
                        key = "chat",
                        iconRes = R.drawable.ic_stream_chat,
                        label = stringResource(R.string.home_chat),
                        onClick = { dialog = StripDialog.CHAT },
                        badge = chatUnread
                    )
                )

                HomeMainItem.DISCORD -> add(
                    StripTile(
                        key = "discord",
                        iconRes = R.drawable.ic_link,
                        label = stringResource(R.string.home_discord),
                        onClick = { openLink(TokitoLinks.DISCORD) }
                    )
                )

                HomeMainItem.CARDS -> add(
                    StripTile(
                        key = "cards",
                        iconRes = R.drawable.ic_dashboard_outlined,
                        label = stringResource(R.string.home_cards),
                        onClick = onOpenAllCards
                    )
                )
            }
        }
        if (account?.isTokiAuthAccount() == true) {
            add(
                StripTile(
                    key = "tokiauth",
                    iconRes = R.drawable.ic_check,
                    label = stringResource(R.string.home_tokiauth),
                    onClick = { dialog = StripDialog.TOKIAUTH }
                )
            )
        }
        //the notice "Unofficial Modified Version" that the license asks for is always one tap away (and always on the screen too)
        add(
            StripTile(
                key = "about",
                iconRes = R.drawable.ic_info_filled,
                label = stringResource(R.string.home_about),
                onClick = { dialog = StripDialog.ABOUT }
            )
        )
        add(
            StripTile(
                key = "customize",
                iconRes = R.drawable.ic_edit_outlined,
                label = stringResource(R.string.tokito_main_customize),
                onClick = onCustomize
            )
        )
    }

    //one section for each run of tiles of the same category (the order that the player chose is kept)
    val sections = sectionsOf(tiles)
    var panel by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    Column(
        modifier = modifier.pointerInput(Unit) {
            //Plag Launcher: the strip is at the bottom now, so pulling it UP opens the Main Menu panel (a sideways drag still moves the strip)
            val threshold = with(density) { 40.dp.toPx() }
            var total = 0f
            var opened = false
            detectVerticalDragGestures(
                onDragStart = {
                    total = 0f
                    opened = false
                },
                onVerticalDrag = { change, amount ->
                    if (opened) return@detectVerticalDragGestures
                    total += amount
                    if (total < -threshold) {
                        opened = true
                        change.consume()
                        panel = true
                    }
                }
            )
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        //the handle that tells the strip can be pulled up
        Box(
            modifier = Modifier
                .padding(bottom = 4.dp)
                .size(width = 40.dp, height = 4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(items = sections, key = { _, section -> section.tiles.first().key }) { index, section ->
                StripSectionView(section = section, showDivider = index > 0)
            }
        }
    }
    if (panel) {
        HomeMainPanel(tiles = tiles, onDismiss = { panel = false })
    }

    when (dialog) {
        StripDialog.NOTICES -> TokitoNoticesDialog(
            onOpenWhatsNew = { dialog = StripDialog.NEWS },
            onDismiss = { dialog = null }
        )

        StripDialog.UPDATES -> TokitoUpdatesDialog(
            installed = installed,
            onOpenPack = { pack ->
                dialog = null
                onOpenModpackPage(pack)
            },
            onOpenModpacks = {
                dialog = null
                onOpenLibrary(HomeLibraryCategory.MODPACKS)
            },
            onDismiss = { dialog = null }
        )

        StripDialog.STREAM -> TokitoStreamDialog(
            onOpenLibrary = { category ->
                dialog = null
                onOpenLibrary(category)
            },
            onOpenLink = openLink,
            onDismiss = { dialog = null }
        )

        StripDialog.SKINS -> TokitoSkinsDialog(onDismiss = { dialog = null })
        StripDialog.NEWS -> TokitoWhatsNewDialog(onDismiss = { dialog = null })
        StripDialog.MUSIC -> TokitoMusicDialog(onDismiss = { dialog = null })
        StripDialog.STATS -> TokitoStatsDialog(onDismiss = { dialog = null })
        StripDialog.NUCLEO -> TokitoNucleoDialog(onOpenLink = openLink, onDismiss = { dialog = null })
        StripDialog.TOKIAUTH -> {
            val name = account?.username
            if (name != null) TokiAuthPasswordDialog(userName = name, onDismiss = { dialog = null })
        }

        StripDialog.CHAT -> TokitoChatDialog(onDismiss = { dialog = null })
        StripDialog.ABOUT -> HomeAboutDialog(onDismiss = { dialog = null })
        null -> Unit
    }
}

/**
 * Plag Launcher: the Main Menu panel (the strip dragged down). Every tile of the strip is here, bigger and together,
 * and a tap on one closes the panel and opens it.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeMainPanel(tiles: List<StripTile>, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogSurface(modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 760.dp)) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.home_menu_panel_title),
                    style = MaterialTheme.typography.titleLarge
                )
                sectionsOf(tiles).forEach { section ->
                    Text(
                        text = stringResource(section.group.labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        section.tiles.forEach { tile ->
                            StripTileView(
                                tile = StripTile(
                                    key = tile.key,
                                    iconRes = tile.iconRes,
                                    label = tile.label,
                                    onClick = {
                                        onDismiss()
                                        tile.onClick()
                                    },
                                    badge = tile.badge,
                                    dot = tile.dot,
                                    highlight = tile.highlight
                                )
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.home_menu_panel_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun libraryTile(key: String, iconRes: Int, label: String, onClick: () -> Unit) =
    StripTile(key = key, iconRes = iconRes, label = label, onClick = onClick)

/** A run of tiles of the same category */
private class StripSection(val group: HomeMainGroup, val tiles: List<StripTile>)

private fun groupOf(key: String): HomeMainGroup = when {
    key == "notices" || key == "updates" -> HomeMainGroup.UPDATES
    key.startsWith("lib_") -> HomeMainGroup.LIBRARY
    key == "modes" || key == "skins" || key == "wallpaper" || key == "news" || key == "music" -> HomeMainGroup.GAME
    key == "stream" || key == "chat" || key == "discord" -> HomeMainGroup.LIVE
    else -> HomeMainGroup.MORE
}

/** Splits the tiles in runs of the same category, so the order that the player chose is never changed */
private fun sectionsOf(tiles: List<StripTile>): List<StripSection> {
    val result = ArrayList<StripSection>()
    var group: HomeMainGroup? = null
    var current = ArrayList<StripTile>()
    for (tile in tiles) {
        val next = groupOf(tile.key)
        val previous = group
        if (previous != null && next != previous) {
            result += StripSection(previous, current)
            current = ArrayList()
        }
        group = next
        current += tile
    }
    val last = group
    if (last != null && current.isNotEmpty()) result += StripSection(last, current)
    return result
}

/** The name of a category, its tiles and (except for the first one) a divider before it */
@Composable
private fun StripSectionView(section: StripSection, showDivider: Boolean) {
    Row(verticalAlignment = Alignment.Bottom) {
        if (showDivider) {
            Box(
                modifier = Modifier
                    .padding(end = 10.dp)
                    .width(1.dp)
                    .height(TileHeight)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            )
        }
        Column {
            Text(
                modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
                text = stringResource(section.group.labelRes),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                maxLines = 1
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                section.tiles.forEach { StripTileView(tile = it) }
            }
        }
    }
}

@Composable
private fun StripTileView(tile: StripTile) {
    val shape = RoundedCornerShape(PlagCorners.of(16.dp))
    Box(
        modifier = Modifier
            .size(width = TileWidth, height = TileHeight)
            .tokitoPanel(shape = shape, tint = MaterialTheme.colorScheme.surfaceContainerLow)
            .clip(shape)
            .clickable(onClick = tile.onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                modifier = Modifier.size(22.dp),
                painter = painterResource(tile.iconRes),
                contentDescription = null,
                tint = if (tile.highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = tile.label,
                style = MaterialTheme.typography.labelSmall,
                lineHeight = 12.sp,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
                color = if (tile.highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
        if (tile.badge > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    text = if (tile.badge > 99) "99+" else tile.badge.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        } else if (tile.dot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

/**
 * The notice of the license ("Unofficial Modified Version", the creators, the credit of OneClient).
 * It is the same card that the old grid shows, so the text is only written once.
 */
@Composable
private fun HomeAboutDialog(onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Box(modifier = Modifier.widthIn(max = 440.dp)) {
            val card = HomeCards.systemCards(emptyList()).firstOrNull()
            if (card != null) card.content()
        }
    }
}
