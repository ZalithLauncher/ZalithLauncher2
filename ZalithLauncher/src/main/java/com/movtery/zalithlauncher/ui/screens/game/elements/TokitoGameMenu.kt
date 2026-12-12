/*
 * Tokito Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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

package com.movtery.zalithlauncher.ui.screens.game.elements

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.tokito.music.TokitoMusic
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.components.BackgroundCard
import com.movtery.zalithlauncher.ui.theme.FpsLight
import com.movtery.zalithlauncher.ui.components.TokitoStreamGameTab
import com.movtery.zalithlauncher.tokito.TokitoChat
import com.movtery.zalithlauncher.ui.components.chat.TokitoChatGameTab
import com.movtery.zalithlauncher.ui.components.music.MiniPlayerChip
import com.movtery.zalithlauncher.ui.components.music.TokitoMusicPanel
import com.movtery.zalithlauncher.ui.theme.backgroundColor
import com.movtery.zalithlauncher.ui.theme.onBackgroundColor
import com.movtery.zalithlauncher.viewmodel.GamepadViewModel

/** The tabs of the game menu, in the order of the row at the top */
private enum class MenuTab(val labelRes: Int, val iconRes: Int) {
    GAME(R.string.menu_tab_game, R.drawable.ic_videogame_asset_outlined),
    GENERAL(R.string.game_tab_overview, R.drawable.ic_dashboard_filled),
    MOUSE(R.string.game_tab_mouse, R.drawable.ic_mouse_filled),
    MODS(R.string.menu_tab_mods, R.drawable.ic_extension_outlined),
    MUSIC(R.string.menu_tab_music, R.drawable.ic_tk_music_note),
    PERFORMANCE(R.string.menu_tab_performance, R.drawable.ic_tk_speed),
    GAMEPAD(R.string.game_tab_gamepad, R.drawable.ic_sports_esports_filled),
    GESTURES(R.string.game_tab_gesture, R.drawable.ic_touch_app_filled),
    GYROSCOPE(R.string.game_tab_gyroscope, R.drawable.ic_mobile_rotate_filled),
    STREAM(R.string.game_tab_stream, R.drawable.ic_stream_bolt),
    CHAT(R.string.game_tab_chat, R.drawable.ic_stream_chat)
}

/**
 * Plag Launcher: the game menu. One overlay over the game (a tap outside it, or the Back button, closes it):
 *
 * - At the top: the logo, the FPS in real time beside it, what is playing (when the music is on) and the
 *   tabs in one row (Game, General, Mouse, Mods and Textures, Music, Performance, Controller, Gestures, Gyroscope,
 *   Stream, Chat). The row scrolls sideways, and so do the pages (swipe).
 * - The panel follows the layout the player chose (the same cards, colors and font of the launcher).
 *
 * It replaces the bottom sheet and the two-sided menu of the old versions.
 */
@Composable
fun TokitoGameMenu(
    visible: Boolean,
    tabIndex: Int,
    onTabChange: (Int) -> Unit,
    onClose: () -> Unit,
    version: Version,
    fps: Int,
    fpsHistory: List<Int>,
    fpsMax: Int,
    fpsMin: Int,
    gamepadViewModel: GamepadViewModel,
    enableTerracotta: Boolean,
    onOpenTerracottaMenu: () -> Unit,
    onSwitchLog: () -> Unit,
    onInputMethod: () -> Unit,
    onSendKeycode: () -> Unit,
    onForceClose: () -> Unit,
    onRefreshWindowSize: () -> Unit,
    onReplacementControl: () -> Unit,
    onEditLayout: () -> Unit,
    onShowToast: (AndroidStringText, Int) -> Unit,
    playerName: String? = null
) {
    val context = LocalContext.current

    //the music follows the menu (the settings of the player say if it plays in the game and if it goes on after)
    LaunchedEffect(visible) {
        if (visible) TokitoMusic.menuOpened(context) else TokitoMusic.menuClosed()
    }
    //the chat connects when the menu is opened (only if the player is in a server of the chat)
    LaunchedEffect(visible) {
        if (visible) TokitoChat.start(context)
    }
    BackHandler(enabled = visible) { onClose() }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(140))
        ) {
            //shadow layer: a tap outside the panel closes the menu
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.4f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onClose
                    )
            )
        }

        AnimatedVisibility(
            modifier = Modifier
                .align(Alignment.Center)
                .safeDrawingPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            visible = visible,
            enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.94f),
            exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.96f)
        ) {
            BackgroundCard(
                shape = RoundedCornerShape(PlagCorners.of(26.dp)),
                influencedByBackground = false,
                modifier = Modifier
                    .widthIn(max = 940.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    //a tap inside the panel must not reach the shadow layer
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {}
                    ),
                colors = CardDefaults.cardColors(
                    containerColor = backgroundColor(),
                    contentColor = onBackgroundColor()
                )
            ) {
                MenuHeader(
                    tabIndex = tabIndex,
                    onTabChange = onTabChange,
                    onClose = onClose,
                    fps = fps
                )
                HorizontalDivider()

                val tabs = MenuTab.entries
                val pagerState = rememberPagerState(
                    initialPage = tabIndex.coerceIn(0, tabs.lastIndex),
                    pageCount = { tabs.size }
                )
                LaunchedEffect(tabIndex) {
                    val target = tabIndex.coerceIn(0, tabs.lastIndex)
                    if (pagerState.currentPage != target) pagerState.animateScrollToPage(target)
                }
                //the pages can be swiped sideways, and the tab follows the page once the swipe settles
                val currentTab by rememberUpdatedState(tabIndex)
                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.settledPage }.collect { page ->
                        if (page != currentTab) onTabChange(page)
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    when (tabs[page]) {
                        MenuTab.GAME -> TokitoGamePage(
                            enableTerracotta = enableTerracotta,
                            onOpenTerracottaMenu = onOpenTerracottaMenu,
                            onSwitchLog = onSwitchLog,
                            onInputMethod = onInputMethod,
                            onSendKeycode = onSendKeycode,
                            onForceClose = onForceClose,
                            onShowToast = onShowToast
                        )
                        MenuTab.GENERAL -> ControlOverview(
                            modifier = Modifier.fillMaxSize(),
                            closeScreen = onClose,
                            onInputMethod = onInputMethod,
                            onSendKeycode = onSendKeycode,
                            onReplacementControl = onReplacementControl,
                            onEditLayout = onEditLayout
                        )
                        MenuTab.MOUSE -> ControlMouse(modifier = Modifier.fillMaxSize())
                        MenuTab.MODS -> TokitoModsPage(version = version)
                        MenuTab.MUSIC -> TokitoMusicPanel(inGame = true)
                        MenuTab.PERFORMANCE -> TokitoPerformancePage(
                            fps = fps,
                            fpsHistory = fpsHistory,
                            fpsMax = fpsMax,
                            fpsMin = fpsMin,
                            onRefreshWindowSize = onRefreshWindowSize
                        )
                        MenuTab.GAMEPAD -> ControlGamepad(
                            modifier = Modifier.fillMaxSize(),
                            gamepadViewModel = gamepadViewModel
                        )
                        MenuTab.GESTURES -> ControlGesture(modifier = Modifier.fillMaxSize())
                        MenuTab.GYROSCOPE -> ControlGyroscope(modifier = Modifier.fillMaxSize())
                        MenuTab.STREAM -> TokitoStreamGameTab(modifier = Modifier.fillMaxSize())
                        MenuTab.CHAT -> TokitoChatGameTab(modifier = Modifier.fillMaxSize(), playerName = playerName)
                    }
                }
            }
        }
    }
}

/** The logo with the FPS beside it, what is playing, the tabs and the close button */
@Composable
private fun MenuHeader(
    tabIndex: Int,
    onTabChange: (Int) -> Unit,
    onClose: () -> Unit,
    fps: Int
) {
    val listState = rememberLazyListState()
    //the chip of the tab that is open stays in view
    LaunchedEffect(tabIndex) {
        listState.animateScrollToItem((tabIndex - 1).coerceAtLeast(0))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Image(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(PlagCorners.of(10.dp))),
            painter = painterResource(R.drawable.tokito_logo),
            contentDescription = null
        )
        FpsChip(fps)
        MiniPlayerChip(onOpen = { onTabChange(MenuTab.MUSIC.ordinal) })
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            state = listState
        ) {
            itemsIndexed(MenuTab.entries) { index, tab ->
                PillChip(
                    selected = index == tabIndex,
                    iconRes = tab.iconRes,
                    text = stringResource(tab.labelRes),
                    badge = if (tab == MenuTab.CHAT) TokitoChat.totalUnread else 0,
                    onClick = { onTabChange(index) }
                )
            }
        }
        IconButton(onClick = onClose) {
            Icon(
                modifier = Modifier.size(22.dp),
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.generic_close)
            )
        }
    }
}

/** The FPS in real time: the numbers are plain and the light beside them has the color of the level (rainbow from 100 FPS) */
@Composable
private fun FpsChip(fps: Int) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(cs.surfaceVariant.copy(alpha = 0.6f))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        FpsLight(fps = fps, diameter = 10.dp)
        Text(
            text = if (fps > 0) fps.toString() else "—",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
            color = cs.onSurface
        )
        Text(
            text = stringResource(R.string.perf_live_fps_unit),
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant
        )
    }
}
