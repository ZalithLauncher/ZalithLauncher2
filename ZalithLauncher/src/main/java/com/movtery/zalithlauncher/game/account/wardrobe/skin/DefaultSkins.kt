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

package com.movtery.zalithlauncher.game.account.wardrobe.skin

/** 一个官方默认皮肤代表槽位 */
data class DefaultSkin(
    /** 官方角色 ID */
    val id: String,
    /** 该槽位固定使用的代表臂型 */
    val model: SkinModelType,
    /** 原始 PNG 的 SHA-256 */
    val sha256: String,
    /** APK 内的原始皮肤资源路径 */
    val assetPath: String,
)

object DefaultSkins {
    val ALEX = DefaultSkin("alex", SkinModelType.ALEX, "99391ed9dff9581ec88daf23b9b028adc9ac91f52889edcff1c982d0923c0cff", "wardrobe/slim/alex.png")
    val ARI = DefaultSkin("ari", SkinModelType.STEVE, "b77bfca4ff607c1d72ad26867549fb7f0a9317c0811424a189d72cd0d47ca32a", "wardrobe/wide/ari.png")
    val EFE = DefaultSkin("efe", SkinModelType.ALEX, "fa3569f027caadcc17efbb1b46f8d0f2830c408cafc774e1f3bf573f4bb7c419", "wardrobe/slim/efe.png")
    val KAI = DefaultSkin("kai", SkinModelType.STEVE, "f5b3af3440257759f074ae07b630a65195d7222241dc7af1189b954cf7fc3f76", "wardrobe/wide/kai.png")
    val MAKENA = DefaultSkin("makena", SkinModelType.ALEX, "197307bf92fb9d3adb5808593c88e48ab152335cc4276db4127ccb82d010ca68", "wardrobe/slim/makena.png")
    val NOOR = DefaultSkin("noor", SkinModelType.ALEX, "09f9306ed924b1adbb97837d4ca8d09d7057731a26cdecd2076bc8601f752589", "wardrobe/slim/noor.png")
    val STEVE = DefaultSkin("steve", SkinModelType.STEVE, "06628f9cef88520da742ab280a01677ce17c99717f964ed89ed791673121094c", "wardrobe/wide/steve.png")
    val SUNNY = DefaultSkin("sunny", SkinModelType.STEVE, "c1cf854c5c244a9f07e84b2faba067c20d3cb1156899ca43f85f0efc9a954270", "wardrobe/wide/sunny.png")
    val ZURI = DefaultSkin("zuri", SkinModelType.STEVE, "adc7f1b62cdf791096493d14c3edc8b36fd940e4bf10093fc48f461b0f0a3dba", "wardrobe/wide/zuri.png")

    val slots = listOf(ALEX, ARI, EFE, KAI, MAKENA, NOOR, STEVE, SUNNY, ZURI)
    val emptySlot = STEVE

    private val byHash = slots.associateBy(DefaultSkin::sha256)

    /** 按代表 PNG 哈希查找默认槽位 */
    fun findByHash(sha256: String): DefaultSkin? = byHash[sha256.lowercase()]
}
