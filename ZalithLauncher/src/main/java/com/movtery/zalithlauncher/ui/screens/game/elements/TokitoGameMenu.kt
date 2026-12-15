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

package com.movtery.zalithlauncher.ui.screens.game.elements

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.TokitoChat
import com.movtery.zalithlauncher.tokito.music.TokitoMusic
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.ui.components.TokitoStreamGameTab
import com.movtery.zalithlauncher.ui.components.chat.TokitoChatGameTab
import com.movtery.zalithlauncher.ui.components.music.MiniPlayerChip
import com.movtery.zalithlauncher.ui.components.music.TokitoMusicIsland
import com.movtery.zalithlauncher.ui.components.music.TokitoMusicPanel
import com.movtery.zalithlauncher.ui.components.pixel.NeonCloseButton
import com.movtery.zalithlauncher.ui.components.pixel.NeonDivider
import com.movtery.zalithlauncher.ui.components.pixel.PixelColors
import com.movtery.zalithlauncher.ui.components.pixel.PixelTheme
import com.movtery.zalithlauncher.ui.theme.FpsLight
import com.movtery.zalithlauncher.ui.theme.NeonLights
import com.movtery.zalithlauncher.ui.theme.PlagCorners
import com.movtery.zalithlauncher.ui.theme.neonGlass
import com.movtery.zalithlauncher.ui.theme.rememberNeonLights
import com.movtery.zalithlauncher.viewmodel.GamepadViewModel

/** The tabs of the game menu: the first half is on the left side, the rest on the right side */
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

/** A rail of categories: a button is 56 dp wide and the rail has room for its glow */
private val RailWidth = 72.dp

/**
 * Plag Launcher: the game menu, Neon 2. It is a small panel of neon glass in the middle of the screen, with the
 * categories in two columns, one on each side of the screen (each column scrolls up and down), so the game can be
 * seen around and behind it. A tap outside the panel, or the Back button, closes it.
 *
 * - The panel has the name of the category, the FPS in real time and the close button on top, and the page below.
 * - The width of the panel is a setting of the player (Game > Menu size).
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
            //a light shadow over the game: a tap on it (outside the panel and the rails) closes the menu
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.18f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onClose
                    )
            )
        }

        AnimatedVisibility(
            modifier = Modifier.fillMaxSize(),
            visible = visible,
            enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.96f),
            exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.97f)
        ) {
            PixelTheme {
                val tabs = MenuTab.entries
                val tab = tabs[tabIndex.coerceIn(0, tabs.lastIndex)]
                val half = (tabs.size + 1) / 2
                val lights = rememberNeonLights()

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                ) {
                    //the panel takes the part of the width that the player chose, never less than what a page needs
                    val fraction = AllSettings.gameMenuSize.state / 100f
                    val upper = maxOf(maxWidth - RailWidth * 2, 260.dp)
                    val panelWidth = minOf(maxOf(maxWidth * fraction, 340.dp), upper)
                    //the music island floats at the top of the screen, so the panel leaves room for it
                    val islandOn = AllSettings.musicIslandEnabled.state && TokitoMusic.current != null

                    TabRail(
                        modifier = Modifier.align(Alignment.CenterStart),
                        tabs = tabs.subList(0, half),
                        selected = tab,
                        lights = lights,
                        onSelect = { onTabChange(it.ordinal) }
                    )
                    TabRail(
                        modifier = Modifier.align(Alignment.CenterEnd),
                        tabs = tabs.subList(half, tabs.size),
                        selected = tab,
                        lights = lights,
                        onSelect = { onTabChange(it.ordinal) }
                    )

                    Column(
                        modifier = Modifier
                            .align(if (islandOn) Alignment.BottomCenter else Alignment.Center)
                            .width(panelWidth)
                            .fillMaxHeight(if (islandOn) 0.84f else 0.94f)
                            .neonGlass(
                                shape = RoundedCornerShape(PlagCorners.of(22.dp)),
                                lights = lights,
                                glow = 7.dp,
                                line = 1.6.dp,
                                fillAlpha = 0.86f,
                                ink = PixelColors.Night,
                                solid = true
                            )
                            .padding(2.dp)
                            .clip(RoundedCornerShape(PlagCorners.of(20.dp)))
                            //a tap inside the panel must not reach the shadow layer
                            .clickable(
                                indication = null,
                                interactionSource = remember { MutableInteractionSource() },
                                onClick = {}
                            )
                    ) {
                        MenuTitleBar(tab = tab, fps = fps, onClose = onClose)
                        if (tab != MenuTab.MUSIC && TokitoMusic.current != null && !islandOn) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                MiniPlayerChip(onOpen = { onTabChange(MenuTab.MUSIC.ordinal) })
                            }
                        }
                        Crossfade(
                            targetState = tab,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            animationSpec = tween(120),
                            label = "gameMenuPage"
                        ) { current ->
                            when (current) {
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

        //the island of the music: it floats over the game (and over this menu) while a song is loaded
        TokitoMusicIsland(inGame = true)
    }
}

/** The top of the panel: the logo, the name of the category, the FPS in real time and the close button */
@Composable
private fun MenuTitleBar(
    tab: MenuTab,
    fps: Int,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Image(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(PlagCorners.of(9.dp))),
            painter = painterResource(R.drawable.tokito_logo),
            contentDescription = null
        )
        Text(
            modifier = Modifier.weight(1f),
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        FpsChip(fps)
        NeonCloseButton(onClick = onClose)
    }
    NeonDivider()
}

/**
 * One of the two columns of categories: it is as high as the screen and its buttons scroll up and down when they do
 * not fit (and stay in the middle when they do).
 */
@Composable
private fun TabRail(
    tabs: List<MenuTab>,
    selected: MenuTab,
    lights: NeonLights,
    onSelect: (MenuTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(RailWidth)
            //a tap between the buttons must not close the menu
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {}
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                //room for the glow of the buttons, so the scroll does not cut it
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            tabs.forEach { tab ->
                RailButton(
                    tab = tab,
                    selected = tab == selected,
                    badge = if (tab == MenuTab.CHAT) TokitoChat.totalUnread else 0,
                    lights = lights,
                    onClick = { onSelect(tab) }
                )
            }
        }
    }
}

/** A category: a piece of neon glass with the icon and the name; the one that is open is lit */
@Composable
private fun RailButton(
    tab: MenuTab,
    selected: Boolean,
    badge: Int,
    lights: NeonLights,
    onClick: () -> Unit
) {
    val dim = remember(lights) {
        NeonLights(main = lights.main.copy(alpha = 0.45f), second = lights.second.copy(alpha = 0.32f))
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val ink = if (selected) Color.White else Color.White.copy(alpha = 0.66f)
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 58.dp)
            .graphicsLayer {
                val scale = if (pressed) 0.94f else 1f
                scaleX = scale
                scaleY = scale
            }
            .neonGlass(
                shape = RoundedCornerShape(PlagCorners.of(16.dp)),
                lights = if (selected) lights else dim,
                glow = if (selected) 6.dp else 2.dp,
                fillAlpha = if (selected) 0.84f else 0.70f,
                flares = selected
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        ) {
            Icon(
                modifier = Modifier.size(22.dp),
                painter = painterResource(tab.iconRes),
                contentDescription = null,
                tint = ink
            )
            Text(
                modifier = Modifier.padding(horizontal = 2.dp),
                text = stringResource(tab.labelRes),
                color = ink,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badge > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(PixelColors.Red)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badge > 99) "99+" else badge.toString(),
                    color = Color.White,
                    fontSize = 8.sp,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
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
