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

package com.movtery.zalithlauncher.game.account.wardrobe.cape

import androidx.annotation.StringRes
import com.movtery.zalithlauncher.R

/**
 * 官方披风别名的展示顺序
 *
 * **未收录的别名按合并首见顺序排在最后**
 */
val DefaultCapeAliasOrder = listOf(
    "Avalanche",            // 2027-12-21
    "Cold Shoulder",        // 2026-12-21
    "Pounce",               // 2026-12-21
    "Winter Wings",         // 2026-12-21
    "Snow Golem",           // 2026-12-01
    "Aurora",               // 2026-09-29
    "Hero",                 // 2026-09-29
    "Twisted",              // 2026-09-29
    "Crafter",              // 2026-05-30
    "Builder",              // 2026-05 TwitchCon，具体日期未知
    "Moonlight Trail",      // 2026-05-27（JE）
    "Zombie Horse",         // 2025-12-18
    "Copper",               // 2025-10-15（JE）
    "Founder's",            // 2025-05-08（JE）
    "Pan",                  // 2025-05-08（JE）
    "Common",               // 2025-05-06
    "Yearn",                // 2025-04-02
    "Home",                 // 2025-03-18
    "Menace",               // 2025-03-18
    "Mojang Office",        // 2024-12-13
    "Minecraft Experience", // 2024-10-23（JE）
    "MCC 15th Year",        // 2024-08-05（JE）
    "Purple Heart",         // 2024-07-01（JE）
    "Follower's",           // 2024-07-01（JE）
    "15th Anniversary",     // 2024-05-17
    "Cherry Blossom",       // 2023-10-26（JE）
    "Vanilla",              // 2022-08-31
    "Migrator",             // 2021-07-09
    "Minecon2016",          // 2016-09-26
    "Cobalt",               // 2016-02
    "MapMaker",             // 2015-12-15
    "Minecon2015",          // 2015-07-09
    "Translator-Chinese",   // 2015-06-04
    "Moderator",            // 2014-12-25
    "Minecon2013",          // 2013-10-30
    "Minecon2012",          // 2012-11-24
    "Translator",           // 2012-05-16
    "Minecon2011",          // 2011-10-10
)

/** 按官方别名查找披风名称字符串资源 */
@StringRes
fun capeLocalResByAlias(alias: String): Int? {
    val localeRes = when (alias) {
        "Migrator" -> R.string.cape_name_migrator
        "MapMaker" -> R.string.cape_name_mapmaker
        "Moderator" -> R.string.cape_name_moderator
        "Translator-Chinese" -> R.string.cape_name_translator_chinese
        "Translator" -> R.string.cape_name_translator
        "Cobalt" -> R.string.cape_name_cobalt
        "Vanilla" -> R.string.cape_name_vanilla
        "Minecon2011" -> R.string.cape_name_minecon2011
        "Minecon2012" -> R.string.cape_name_minecon2012
        "Minecon2013" -> R.string.cape_name_minecon2013
        "Minecon2015" -> R.string.cape_name_minecon2015
        "Minecon2016" -> R.string.cape_name_minecon2016
        "Cherry Blossom" -> R.string.cape_name_cherry_blossom
        "15th Anniversary" -> R.string.cape_name_15_th_anniversary
        "Purple Heart" -> R.string.cape_name_purple_heart
        "Follower's" -> R.string.cape_name_follower_s
        "MCC 15th Year" -> R.string.cape_name_mcc_15_th_year
        "Minecraft Experience" -> R.string.cape_name_minecraft_experience
        "Mojang Office" -> R.string.cape_name_mojang_office
        "Home" -> R.string.cape_name_home
        "Menace" -> R.string.cape_name_menace
        "Yearn" -> R.string.cape_name_yearn
        "Common" -> R.string.cape_name_common
        "Pan" -> R.string.cape_name_pan
        "Founder's" -> R.string.cape_name_founder_s
        "Copper" -> R.string.cape_name_copper
        "Zombie Horse" -> R.string.cape_name_zombie_horse
        "Builder" -> R.string.cape_name_builder
        "Crafter" -> R.string.cape_name_crafter
        "Twisted" -> R.string.cape_name_twisted
        "Hero" -> R.string.cape_name_hero
        "Aurora" -> R.string.cape_name_aurora
        "Snow Golem" -> R.string.cape_name_snow_golem
        "Cold Shoulder" -> R.string.cape_name_cold_shoulder
        "Pounce" -> R.string.cape_name_pounce
        "Winter Wings" -> R.string.cape_name_winter_wings
        "Avalanche" -> R.string.cape_name_avalanche
        else -> null
    }

    return localeRes
}