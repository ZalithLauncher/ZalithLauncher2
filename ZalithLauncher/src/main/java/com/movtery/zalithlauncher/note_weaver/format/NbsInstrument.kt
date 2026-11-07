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

package com.movtery.zalithlauncher.note_weaver.format

/**
 * NBS 的原版乐器（ID 0-15）与其在游戏 assets 索引中的候选资源键
 *
 * 主键位 minecraft/sounds/note/&lt;名&gt;.ogg 自 1.8.9 起沿用至今，
 * block/note_block/ 键位是游戏 jar 内路径，仅作布局差异时的兜底候选
 */
enum class NbsInstrument(
    val id: Int,
    /** 1.14+ 资源文件名（不含路径与扩展名） */
    val soundName: String,
    /** assets 索引中的完整候选键，按优先级排列 */
    val assetKeys: List<String>
) {
    HARP(0, "harp", keys("harp")),
    BASS(1, "bass", keys("bass")),
    BASEDRUM(2, "basedrum", keys("bd", indexName = "basedrum")),
    SNARE(3, "snare", keys("snare")),
    HAT(4, "hat", keys("hat")),
    GUITAR(5, "guitar", keys("guitar")),
    FLUTE(6, "flute", keys("flute")),
    BELL(7, "bell", keys("bell")),
    CHIME(8, "chime", keys("icechime", indexName = "chime")),
    XYLOPHONE(9, "xylophone", keys("xylobone", indexName = "xylophone")),
    IRON_XYLOPHONE(10, "iron_xylophone", keys("iron_xylophone")),
    COW_BELL(11, "cow_bell", keys("cow_bell")),
    DIDGERIDOO(12, "didgeridoo", keys("didgeridoo")),
    BIT(13, "bit", keys("bit")),
    BANJO(14, "banjo", keys("banjo")),
    PLING(15, "pling", keys("pling"));

    companion object {
        /** NBS 原版乐器数量 */
        const val VANILLA_COUNT = 16
        /**
         * 旧时代谱面自定义乐器的默认起始槽位
         * （v3 之前 原版乐器只到 9）
         */
        const val LEGACY_CUSTOM_INSTRUMENT_FIRST_INDEX = 10

        private val byId = entries.associateBy { it.id }

        fun fromId(id: Int): NbsInstrument? = byId[id]
    }
}

private fun keys(noteName: String, indexName: String = noteName): List<String> = listOf(
    "minecraft/sounds/note/$noteName.ogg",
    "minecraft/sounds/block/note_block/$indexName.ogg"
)
