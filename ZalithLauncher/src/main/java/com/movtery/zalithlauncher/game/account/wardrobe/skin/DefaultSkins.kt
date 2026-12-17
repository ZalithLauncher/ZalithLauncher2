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

/** 官方默认皮肤的臂型变体：同一角色在某一种臂型下的官方皮肤 */
data class DefaultSkinVariant(
    /** 变体适配的臂型 */
    val model: SkinModelType,
    /** 变体 PNG 的 SHA-256 */
    val sha256: String,
    /** 变体资源路径 */
    val assetPath: String,
)

/** 一个官方默认皮肤代表槽位，承载该角色粗/细臂两款官方皮肤 */
data class DefaultSkin(
    /** 官方角色 ID */
    val id: String,
    /** 官方默认臂型 */
    val defaultModel: SkinModelType,
    /** 粗臂变体 */
    val wide: DefaultSkinVariant,
    /** 细臂变体 */
    val slim: DefaultSkinVariant,
) {
    /** 官方默认臂型对应的变体 */
    val defaultVariant: DefaultSkinVariant
        get() = if (defaultModel == SkinModelType.ALEX) slim else wide

    /** 指定臂型的官方皮肤变体 */
    fun variantFor(model: SkinModelType): DefaultSkinVariant =
        if (model == SkinModelType.ALEX) slim else wide
}

object DefaultSkins {
    val ALEX = DefaultSkin(
        id = "alex",
        defaultModel = SkinModelType.ALEX,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "c8d78144f653a903d5b4118b94bd808c5522edc300bca3b674a2ffbb3a388dfd", "wardrobe/wide/alex.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "99391ed9dff9581ec88daf23b9b028adc9ac91f52889edcff1c982d0923c0cff", "wardrobe/slim/alex.png"),
    )
    val ARI = DefaultSkin(
        id = "ari",
        defaultModel = SkinModelType.STEVE,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "b77bfca4ff607c1d72ad26867549fb7f0a9317c0811424a189d72cd0d47ca32a", "wardrobe/wide/ari.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "448bda6817fa3894632cc11751f3f080dde917b2ad1679ed106f107984289560", "wardrobe/slim/ari.png"),
    )
    val EFE = DefaultSkin(
        id = "efe",
        defaultModel = SkinModelType.ALEX,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "6e2e2d07136d057997b62ed5a256a577a7678d6f0ef05a7a402cb5096a11143d", "wardrobe/wide/efe.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "fa3569f027caadcc17efbb1b46f8d0f2830c408cafc774e1f3bf573f4bb7c419", "wardrobe/slim/efe.png"),
    )
    val KAI = DefaultSkin(
        id = "kai",
        defaultModel = SkinModelType.STEVE,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "f5b3af3440257759f074ae07b630a65195d7222241dc7af1189b954cf7fc3f76", "wardrobe/wide/kai.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "00b90f287beba1068032ee973f8b890394a6999f9f1b6ce5db7e58ca47384760", "wardrobe/slim/kai.png"),
    )
    val MAKENA = DefaultSkin(
        id = "makena",
        defaultModel = SkinModelType.ALEX,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "e58a664738d0073c348265052ab60a0ebf15f271a1b6aaeec0e47c027bc7cd0e", "wardrobe/wide/makena.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "197307bf92fb9d3adb5808593c88e48ab152335cc4276db4127ccb82d010ca68", "wardrobe/slim/makena.png"),
    )
    val NOOR = DefaultSkin(
        id = "noor",
        defaultModel = SkinModelType.ALEX,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "66343b7a4d6a63af1abed71437728794a9c5d5fc666a10a3cce666e5759ac3ff", "wardrobe/wide/noor.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "09f9306ed924b1adbb97837d4ca8d09d7057731a26cdecd2076bc8601f752589", "wardrobe/slim/noor.png"),
    )
    val STEVE = DefaultSkin(
        id = "steve",
        defaultModel = SkinModelType.STEVE,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "06628f9cef88520da742ab280a01677ce17c99717f964ed89ed791673121094c", "wardrobe/wide/steve.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "1ff866cb8418b18d0052089cff27dfb90f8fc9727a8cea83e0e876819b58ce19", "wardrobe/slim/steve.png"),
    )
    val SUNNY = DefaultSkin(
        id = "sunny",
        defaultModel = SkinModelType.STEVE,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "c1cf854c5c244a9f07e84b2faba067c20d3cb1156899ca43f85f0efc9a954270", "wardrobe/wide/sunny.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "32ff3be1394115bbbbcb3b6aea20f0cd496338d31a5341ef73cf1df6bc963dbe", "wardrobe/slim/sunny.png"),
    )
    val ZURI = DefaultSkin(
        id = "zuri",
        defaultModel = SkinModelType.STEVE,
        wide = DefaultSkinVariant(SkinModelType.STEVE, "adc7f1b62cdf791096493d14c3edc8b36fd940e4bf10093fc48f461b0f0a3dba", "wardrobe/wide/zuri.png"),
        slim = DefaultSkinVariant(SkinModelType.ALEX, "4f9333c958c31268fc813db3b424fb1354d81085ba0be6b112c809390847e350", "wardrobe/slim/zuri.png"),
    )

    val slots = listOf(ALEX, ARI, EFE, KAI, MAKENA, NOOR, STEVE, SUNNY, ZURI)
    val emptySlot = STEVE

    private val byId = slots.associateBy(DefaultSkin::id)

    /** 全部臂型变体到所属角色的索引，按内容哈希查找 */
    private val byHash: Map<String, Pair<DefaultSkin, DefaultSkinVariant>> = buildMap {
        slots.forEach { skin ->
            listOf(skin.wide, skin.slim).forEach { variant ->
                put(variant.sha256, skin to variant)
            }
        }
    }

    /** 按内容哈希查找角色槽位；任意臂型变体均命中 */
    fun findByHash(sha256: String): DefaultSkin? = byHash[sha256.lowercase()]?.first

    /** 按内容哈希查找变体适配的臂型 */
    fun findVariantModelByHash(sha256: String): SkinModelType? =
        byHash[sha256.lowercase()]?.second?.model
}
