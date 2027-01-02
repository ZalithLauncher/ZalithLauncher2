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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.LauncherSettings
import com.movtery.zalithlauncher.ui.screens.content.elements.backgroundGlass
import com.movtery.zalithlauncher.ui.screens.content.home.server.ServerCardCreationDialog
import com.movtery.zalithlauncher.ui.screens.content.home.server.ServerCardManager
import com.movtery.zalithlauncher.ui.screens.content.home.server.ServerCardSettingsHost
import com.movtery.zalithlauncher.ui.screens.content.home.version.VersionCardManager
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import ui.feice.mochi.list.MochiEditableGrid
import ui.feice.mochi.list.MochiGridActionLabels
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.material3.materialMochiColorScheme
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiHostTheme
import ui.feice.mochi.theme.MochiShadows
import ui.feice.mochi.theme.defaultShapes
import ui.feice.mochi.theme.defaultTextStyles

/** 网格每列的最小宽度 */
private val MinColumnWidth = 188.dp
/** 卡片高度，随字体缩放增高 */
private val CardHeight = 108.dp
/** 卡片之间的间距 */
private val CardSpacing = 12.dp
/** 调整态下卡片内容的不透明度 */
private const val AdjustingContentAlpha = 0.4f
/** 选中描边的形状，与网格绘制的卡片圆角一致 */
private val SelectedCardShape = MochiRoundedRectangle(MochiListDefaults.SectionCorner)

/** 主页网格的卡片操作 */
private sealed interface HomeCardOperation {
    data object None : HomeCardOperation
    /** 打开服务器卡片的设置对话框 */
    data class ServerCardSettings(val cardId: String) : HomeCardOperation
    /** 打开服务器卡片新建对话框 */
    data object AddServerCard : HomeCardOperation
}

/**
 * 主页网格：系统卡片列 + 可编辑的用户卡片网格，
 * 负责卡片记录同步与服务器卡片的可见性上报。
 */
@Composable
fun HomeGrid(
    state: HomeGridState,
    isVisible: Boolean,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    // 滚动视口在根布局坐标系中的矩形
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val systemCardBounds = remember { mutableStateMapOf<String, Rect>() }
    // 长按调整工具栏触发的卡片操作
    var operation by remember { mutableStateOf<HomeCardOperation>(HomeCardOperation.None) }
    var addMenuExpanded by remember { mutableStateOf(false) }
    var addMenuAnchor by remember { mutableStateOf(Offset.Zero) }
    var pendingRevealCardId by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = state.isAdjusting) {
        state.exitAdjusting()
    }

    // 卡片移除回调：同步各卡片管理器的记录
    LaunchedEffect(state) {
        state.onCardRemoved = { cardId ->
            VersionCardManager.removeCard(cardId)
            ServerCardManager.removeCard(cardId)
        }
    }

    // 与版本卡片记录保持同步：记录存在而网格缺卡时补齐
    LaunchedEffect(Unit) {
        VersionCardManager.cards.collect { states ->
            states.forEach { cardState ->
                state.addCard(HomeCards.VERSION_CARD_TYPE_ID, cardState.record.cardId)
            }
        }
    }

    // 与服务器卡片记录保持同步：记录存在而网格缺卡时补齐
    LaunchedEffect(Unit) {
        ServerCardManager.cards.collect { states ->
            states.forEach { cardState ->
                state.addCard(HomeCards.SERVER_CARD_TYPE_ID, cardState.record.cardId)
            }
        }
    }

    // 新卡进入网格后，将其滚动到视口上缘附近
    LaunchedEffect(pendingRevealCardId, state.cards) {
        val cardId = pendingRevealCardId ?: return@LaunchedEffect
        if (state.cards.none { it.id == cardId }) return@LaunchedEffect
        // 等待新卡完成布局
        val bounds = snapshotFlow { state.boundsOf(cardId) }.filterNotNull().first()
        val target = with(density) { 12.dp.toPx() }
        val scrollTarget = (scrollState.value + bounds.top - viewport.top - target)
            .roundToInt()
            .coerceAtLeast(0)
        // 等网格高度动画基本稳定，避免滚动被旧的 maxValue 截断
        withTimeoutOrNull(1_000.milliseconds) {
            var previousMax = -1
            var stableFrames = 0
            while (true) {
                val maxValue = scrollState.maxValue
                if (maxValue != Int.MAX_VALUE && maxValue >= scrollTarget) break
                stableFrames = if (maxValue != Int.MAX_VALUE && maxValue == previousMax) {
                    stableFrames + 1
                } else {
                    0
                }
                if (stableFrames >= 2) break
                previousMax = maxValue
                withFrameNanos { }
            }
        }
        scrollState.animateScrollTo(scrollTarget)
        pendingRevealCardId = null
    }

    // 服务器卡片可见性：可见 = 屏幕可见 ∧ App 前台 ∧ 卡片矩形与滚动视口相交，
    // 新进入可见集合的卡片会触发一次静默刷新（15s 冷却由管理器约束）
    val isVisibleState = rememberUpdatedState(isVisible)
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            resumed = event == Lifecycle.Event.ON_RESUME
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(state) {
        snapshotFlow {
            if (!isVisibleState.value || !resumed || viewport.isEmpty) {
                emptySet()
            } else {
                state.cards.mapNotNullTo(mutableSetOf()) { card ->
                    if (card.typeId != HomeCards.SERVER_CARD_TYPE_ID) return@mapNotNullTo null
                    val rect = state.boundsOf(card.id) ?: return@mapNotNullTo null
                    if (rect.bottom >= viewport.top && rect.top <= viewport.bottom) card.id else null
                }
            }
        }.distinctUntilChanged().collect { ids ->
            ServerCardManager.onVisibleCardsChanged(ids)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                viewport = coordinates.rectInRoot()
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (down.isConsumed) return@awaitEachGesture

                    val rootPosition = viewport.topLeft + down.position
                    if (state.hasCardAt(rootPosition)) return@awaitEachGesture
                    if (systemCardBounds.values.any { it.contains(rootPosition) }) {
                        return@awaitEachGesture
                    }

                    // 调整态：点按空白处退出
                    if (state.isAdjusting) {
                        val up = waitForUpOrCancellation()
                        if (up != null && (up.position - down.position).getDistance() <= viewConfiguration.touchSlop) {
                            state.exitAdjusting()
                        }
                        return@awaitEachGesture
                    }

                    val longPressed = awaitHomeLongPressOrAbort(
                        pointerId = down.id,
                        startPosition = down.position,
                        slopPx = viewConfiguration.touchSlop,
                        timeoutMillis = viewConfiguration.longPressTimeoutMillis
                    )
                    if (!longPressed) return@awaitEachGesture

                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    addMenuAnchor = down.position
                    addMenuExpanded = true
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val systemCards = HomeCards.systemCards()
            if (!systemCards.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    systemCards.forEach { systemCard ->
                        key(systemCard.id) {
                            Box(modifier = Modifier.padding(horizontal = 6.dp)) {
                                Box(
                                    modifier = Modifier.onGloballyPositioned { coordinates ->
                                        systemCardBounds[systemCard.id] = coordinates.boundsInRoot()
                                    }
                                ) {
                                    systemCard.content()
                                }
                            }
                        }
                    }
                }
            }

            HomeCardGrid(
                state = state,
                scrollState = scrollState,
                modifier = Modifier.padding(
                    start = 6.dp,
                    top = 6.dp,
                    end = 6.dp,
                    // 调整态为底部操作栏留出空间，使最后一排卡片可以滚动到操作栏上方
                    bottom = if (state.isAdjusting) 72.dp else 20.dp
                )
            )
        }

        // 零尺寸锚点让菜单从主页内容区的长按位置展开
        Box(
            modifier = Modifier.offset {
                IntOffset(
                    x = addMenuAnchor.x.roundToInt(),
                    y = addMenuAnchor.y.roundToInt()
                )
            }
        ) {
            HomeAddCardMenu(
                expanded = addMenuExpanded,
                onDismissRequest = { addMenuExpanded = false },
                onVersionSelected = { version ->
                    pendingRevealCardId = VersionCardManager.addCard(version)
                },
                onAddServer = {
                    operation = HomeCardOperation.AddServerCard
                }
            )
        }

        //调整态底部操作栏
        AnimatedVisibility(
            visible = state.isAdjusting,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 9.dp)
        ) {
            AdjustingBar(
                state = state,
                onShowSettings = {
                    operation = HomeCardOperation.ServerCardSettings(it)
                }
            )
        }
    }

    HomeCardOperation(
        operation = operation,
        onChange = { operation = it },
        onServerCardAdded = { pendingRevealCardId = it }
    )
}

/**
 * 用户卡片网格：长按卡片直接拖动排序，松手后选中该卡片进入调整态
 */
@Composable
private fun HomeCardGrid(
    state: HomeGridState,
    scrollState: ScrollState,
    modifier: Modifier = Modifier
) {
    val containerColor = cardColor()
    val contentColor = onCardColor()
    val hostIndication = LocalIndication.current
    val colors = materialMochiColorScheme()

    MochiHostTheme(
        // 网格以这两个角色绘制浅色、深色模式下的卡片底色
        colors = remember(colors, containerColor, contentColor) {
            colors.copy(
                surfaceContainerLowest = containerColor,
                surfaceContainer = containerColor,
                onSurface = contentColor
            )
        },
        textStyles = defaultTextStyles(),
        shapes = defaultShapes(),
        shadows = remember { MochiShadows() }
    ) {
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            // 与网格内部的列数算法一致，用于推导卡片的宽度档位
            val columns = with(density) {
                val spacing = CardSpacing.roundToPx()
                (constraints.maxWidth + spacing) / (MinColumnWidth.roundToPx() + spacing)
            }.coerceAtLeast(1)

            MochiEditableGrid(
                items = remember(state.cards) { state.cards.toImmutableList() },
                key = { it.id },
                onMove = state::move,
                span = { it.span },
                // 仅调整态提供宽度手柄；排序始终可用
                onSpanChange = if (state.isAdjusting) {
                    { card, span -> state.resize(card.id, span) }
                } else {
                    null
                },
                scrollState = scrollState,
                minColumnWidth = MinColumnWidth,
                rowHeight = CardHeight * density.fontScale.coerceAtLeast(1f),
                spacing = CardSpacing,
                actionLabels = MochiGridActionLabels(
                    earlier = stringResource(R.string.home_card_move_earlier),
                    later = stringResource(R.string.home_card_move_later),
                    wider = stringResource(R.string.home_card_widen),
                    narrower = stringResource(R.string.home_card_narrow)
                )
            ) { card, span ->
                CompositionLocalProvider(
                    LocalIndication provides hostIndication,
                    LocalContentColor provides contentColor
                ) {
                    HomeCardItem(
                        state = state,
                        card = card,
                        width = HomeCardWidth.of(span, columns),
                        containerColor = containerColor
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeCardItem(
    state: HomeGridState,
    card: HomeCard,
    width: HomeCardWidth,
    containerColor: Color
) {
    DisposableEffect(state, card.id) {
        onDispose { state.onCardDisposed(card.id) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { state.onCardPositioned(card.id, it.rectInRoot()) }
            .onLongPressReleased(card.id) { state.startAdjusting(card.id) }
            .backgroundGlass(
                blur = LauncherSettings.backgroundBlur.state,
                color = containerColor,
                enabled = true
            )
    ) {
        // 调整态下淡化卡片内容，避免卡内按钮与右下角的宽度手柄混在一起
        val contentAlpha by animateFloatAsState(if (state.isAdjusting) AdjustingContentAlpha else 1f)
        Box(modifier = Modifier.graphicsLayer { alpha = contentAlpha }) {
            HomeCards.userCardTypes[card.typeId]?.invoke(card.id, width)
        }

        // 调整态下覆盖卡片内容，点按改为选中卡片
        if (state.isAdjusting) {
            val border = if (state.adjustingCardId == card.id) {
                Modifier.border(
                    width = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = SelectedCardShape
                )
            } else {
                Modifier
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(border)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = { state.startAdjusting(card.id) }
                    )
            )
        }
    }
}

/**
 * 长按并抬手后回调，只观察手势而不消费事件。
 * 必须等到抬手：拖动途中切换调整态会使网格重建手势会话，导致拖动被取消。
 */
private fun Modifier.onLongPressReleased(
    cardId: String,
    onReleased: () -> Unit
): Modifier = pointerInput(cardId) {
    awaitEachGesture {
        val down = awaitFirstDown(pass = PointerEventPass.Initial)
        val aborted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Final).changes.singleOrNull() ?: break
                if (change.id != down.id || !change.pressed) break
                if (change.previousPressed && change.isConsumed) break
                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
            true
        }
        if (aborted != null) return@awaitEachGesture

        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Final).changes.singleOrNull() ?: break
            if (change.id != down.id) break
            if (!change.pressed) {
                onReleased()
                break
            }
        }
    }
}

/** 在根布局坐标系中的矩形，不受父布局裁剪 */
private fun LayoutCoordinates.rectInRoot(): Rect = Rect(positionInRoot(), size.toSize())

@Composable
private fun HomeCardOperation(
    operation: HomeCardOperation,
    onChange: (HomeCardOperation) -> Unit,
    onServerCardAdded: (String) -> Unit
) {
    when (operation) {
        is HomeCardOperation.None -> {}
        is HomeCardOperation.ServerCardSettings -> {
            ServerCardSettingsHost(
                cardId = operation.cardId,
                onDismiss = { onChange(HomeCardOperation.None) }
            )
        }
        is HomeCardOperation.AddServerCard -> {
            ServerCardCreationDialog(
                onDismissRequest = { onChange(HomeCardOperation.None) },
                onCardAdded = onServerCardAdded
            )
        }
    }
}

/**
 * 调整态底部操作栏
 */
@Composable
private fun AdjustingBar(
    state: HomeGridState,
    onShowSettings: (String) -> Unit
) {
    val adjustingId = state.adjustingCardId
    val isServerCard = remember(state.cards, adjustingId) {
        state.cards.firstOrNull { it.id == adjustingId }?.typeId == HomeCards.SERVER_CARD_TYPE_ID
    }

    Surface(
        modifier = Modifier.padding(all = 3.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp
    ) {
        Row(
            modifier = Modifier.padding(all = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(visible = isServerCard && adjustingId != null) {
                IconButton(
                    modifier = Modifier.size(34.dp),
                    onClick = { adjustingId?.let(onShowSettings) }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings_filled),
                        contentDescription = stringResource(R.string.generic_setting)
                    )
                }
                Spacer(Modifier.width(2.dp))
            }

            IconButton(
                modifier = Modifier.size(34.dp),
                enabled = adjustingId != null,
                onClick = { adjustingId?.let(state::removeCard) }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete_filled),
                    tint = MaterialTheme.colorScheme.error,
                    contentDescription = stringResource(R.string.generic_delete)
                )
            }

            Spacer(Modifier.width(2.dp))

            IconButton(
                modifier = Modifier.size(34.dp),
                onClick = { state.exitAdjusting() }
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.generic_done)
                )
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitHomeLongPressOrAbort(
    pointerId: PointerId,
    startPosition: Offset,
    slopPx: Float,
    timeoutMillis: Long
): Boolean {
    try {
        withTimeout(timeoutMillis) {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == pointerId } ?: continue
                if (change.isConsumed || !change.pressed) return@withTimeout
                if ((change.position - startPosition).getDistance() > slopPx) return@withTimeout
            }
        }
    } catch (_: PointerEventTimeoutCancellationException) {
        return true
    }
    return false
}
