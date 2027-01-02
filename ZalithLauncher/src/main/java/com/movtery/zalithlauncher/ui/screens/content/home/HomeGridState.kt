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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/** 主页网格中的一张用户卡片，[span] 为期望占用的列数 */
data class HomeCard(
    val id: String,
    val typeId: String,
    val span: Int = 1
)

/**
 * 主页网格的状态持有者：卡片的先后顺序即网格中的排列顺序
 * @param onLayoutChanged 卡片增删、排序或宽度变化后的回调（用于持久化）
 */
@Stable
class HomeGridState(
    initialCards: List<HomeCard>,
    private val onLayoutChanged: (List<HomeCard>) -> Unit
) {
    /** 全部用户卡片 */
    var cards by mutableStateOf(initialCards)
        private set

    /** 处于调整态（长按选中）的卡片 id */
    var adjustingCardId by mutableStateOf<String?>(null)
        private set

    /** 是否处于调整态 */
    val isAdjusting: Boolean get() = adjustingCardId != null

    /** 卡片被移除后的回调（用于同步外部与该卡片关联的数据） */
    var onCardRemoved: (cardId: String) -> Unit = {}

    /** 各卡片在根布局坐标系中的矩形，未经滚动视口裁剪 */
    private val cardBounds = mutableStateMapOf<String, Rect>()

    /** 在末尾追加一张卡片，已存在相同 id 时忽略 */
    fun addCard(typeId: String, id: String) {
        if (cards.any { it.id == id }) return
        updateCards(cards + HomeCard(id = id, typeId = typeId))
    }

    /** 移除一张卡片，移除选中的卡片时退出调整态 */
    fun removeCard(id: String) {
        if (cards.none { it.id == id }) return
        if (adjustingCardId == id) adjustingCardId = null
        updateCards(cards.filterNot { it.id == id })
        onCardRemoved(id)
    }

    /** 将第 [from] 张卡片移动到第 [to] 位 */
    fun move(from: Int, to: Int) {
        if (from == to || from !in cards.indices || to !in cards.indices) return
        updateCards(cards.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** 调整卡片占用的列数 */
    fun resize(id: String, span: Int) {
        updateCards(cards.map { if (it.id == id) it.copy(span = span.coerceAtLeast(1)) else it })
    }

    /** 选中一张卡片并进入调整态 */
    fun startAdjusting(id: String) {
        if (cards.any { it.id == id }) adjustingCardId = id
    }

    /** 退出调整态 */
    fun exitAdjusting() {
        adjustingCardId = null
    }

    fun onCardPositioned(id: String, bounds: Rect) {
        cardBounds[id] = bounds
    }

    fun onCardDisposed(id: String) {
        cardBounds.remove(id)
    }

    /** 卡片在根布局坐标系中的矩形，尚未布局时为 null */
    fun boundsOf(id: String): Rect? = cardBounds[id]

    /** 根布局坐标 [position] 处是否有卡片 */
    fun hasCardAt(position: Offset): Boolean = cardBounds.values.any { it.contains(position) }

    private fun updateCards(newCards: List<HomeCard>) {
        if (newCards == cards) return
        cards = newCards
        onLayoutChanged(newCards)
    }
}

/** 创建主页网格状态，并读取持久化的卡片布局 */
@Composable
fun rememberHomeGridState(): HomeGridState = remember {
    HomeGridState(
        initialCards = HomeGridStore.load(),
        onLayoutChanged = HomeGridStore::save
    )
}
