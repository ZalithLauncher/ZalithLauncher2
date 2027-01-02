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

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.tencent.mmkv.MMKV
import kotlin.math.roundToInt

/** 旧版自由网格中，相当于现在一列宽度的单元格数（每格约 20dp） */
private const val LEGACY_CELLS_PER_COLUMN = 10f

/**
 * 单张卡片的持久化数据。
 * [x]、[y]、[width] 仅存在于旧版自由网格的数据中，只用于迁移
 */
data class HomeCardSnapshot(
    @SerializedName("id")
    val id: String? = null,
    @SerializedName("type")
    val type: String? = null,
    @SerializedName("span")
    val span: Int? = null,
    @SerializedName("x")
    val x: Int? = null,
    @SerializedName("y")
    val y: Int? = null,
    @SerializedName("width")
    val width: Int? = null
)

/** 网格布局的持久化数据，列表顺序即卡片的排列顺序 */
data class HomeGridSnapshot(
    @SerializedName("cards")
    val cards: List<HomeCardSnapshot?>? = null
)

/**
 * 将快照还原为卡片列表：
 * 旧版数据按阅读顺序（先行后列）排列，并由单元格宽度折算列数；
 * 缺少 id、类型未知或 id 重复的卡片会被丢弃。
 */
internal fun HomeGridSnapshot.toHomeCards(knownTypes: Set<String>): List<HomeCard> {
    val snapshots = cards.orEmpty().filterNotNull()
    val ordered = if (snapshots.any { it.span == null }) {
        snapshots.sortedWith(compareBy({ it.y ?: 0 }, { it.x ?: 0 }))
    } else {
        snapshots
    }
    return ordered.mapNotNull { snapshot ->
        val id = snapshot.id ?: return@mapNotNull null
        val type = snapshot.type?.takeIf { it in knownTypes } ?: return@mapNotNull null
        val span = snapshot.span ?: ((snapshot.width ?: 0) / LEGACY_CELLS_PER_COLUMN).roundToInt()
        HomeCard(id = id, typeId = type, span = span.coerceAtLeast(1))
    }.distinctBy { it.id }
}

/** 解析布局 JSON，数据为空或损坏时返回空列表 */
internal fun Gson.parseHomeCards(json: String?, knownTypes: Set<String>): List<HomeCard> {
    if (json.isNullOrBlank()) return emptyList()
    return runCatching {
        fromJson(json, HomeGridSnapshot::class.java)?.toHomeCards(knownTypes)
    }.getOrNull().orEmpty()
}

internal fun Gson.encodeHomeCards(cards: List<HomeCard>): String = toJson(
    HomeGridSnapshot(
        cards = cards.map { HomeCardSnapshot(id = it.id, type = it.typeId, span = it.span) }
    )
)

/**
 * 主页网格布局的持久化：
 * 使用主页网格专用的 MMKV 实例存储 Gson 序列化的 JSON，与启动器设置存储分离，
 * 系统卡片不参与持久化。
 */
object HomeGridStore {
    private const val KEY_LAYOUT = "homeCardLayout"

    private val mmkv: MMKV by lazy { MMKV.mmkvWithID("home_grid") }

    private val gson = Gson()

    /** 读取卡片布局，无有效数据时返回空列表 */
    fun load(): List<HomeCard> =
        gson.parseHomeCards(mmkv.decodeString(KEY_LAYOUT, ""), HomeCards.userCardTypes.keys)

    /** 保存卡片布局（仅用户卡片参与持久化） */
    fun save(cards: List<HomeCard>) {
        mmkv.encode(KEY_LAYOUT, gson.encodeHomeCards(cards))
    }
}
