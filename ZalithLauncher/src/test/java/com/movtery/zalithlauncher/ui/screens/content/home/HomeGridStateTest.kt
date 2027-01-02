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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeGridStateTest {
    private val gson = Gson()
    private val types = setOf("version_card", "server_card")

    private fun parse(json: String?) = gson.parseHomeCards(json, types)

    @Test
    fun `legacy layout is migrated in reading order`() {
        val json = """
            {"columns":26,"cards":[
              {"id":"c","type":"server_card","x":0,"y":6,"width":26,"height":6},
              {"id":"b","type":"version_card","x":13,"y":0,"width":13,"height":6},
              {"id":"a","type":"version_card","x":0,"y":0,"width":4,"height":12}
            ]}
        """.trimIndent()
        assertEquals(
            listOf(
                HomeCard("a", "version_card", 1),
                HomeCard("b", "version_card", 1),
                HomeCard("c", "server_card", 3)
            ),
            parse(json)
        )
    }

    @Test
    fun `new layout keeps order and span`() {
        val cards = listOf(
            HomeCard("b", "server_card", 2),
            HomeCard("a", "version_card", 1)
        )
        assertEquals(cards, parse(gson.encodeHomeCards(cards)))
    }

    @Test
    fun `invalid entries are dropped`() {
        val json = """
            {"cards":[null,
              {"type":"version_card","span":1},
              {"id":null,"type":"version_card","span":1},
              {"id":"x","type":"unknown","span":1},
              {"id":"a","type":"version_card","span":0},
              {"id":"a","type":"server_card","span":3}
            ]}
        """.trimIndent()
        assertEquals(listOf(HomeCard("a", "version_card", 1)), parse(json))
    }

    @Test
    fun `broken json yields an empty layout`() {
        listOf(null, "", "null", "{", "[]", "{}", """{"cards":null}""").forEach {
            assertEquals(emptyList<HomeCard>(), parse(it))
        }
    }

    @Test
    fun `state changes are reported`() {
        var saved = emptyList<HomeCard>()
        val removed = mutableListOf<String>()
        val state = HomeGridState(emptyList()) { saved = it }
        state.onCardRemoved = { removed += it }

        state.addCard("version_card", "a")
        state.addCard("version_card", "b")
        state.addCard("server_card", "a")
        assertEquals(listOf("a", "b"), saved.map { it.id })

        state.move(0, 1)
        state.resize("a", 2)
        assertEquals(listOf(HomeCard("b", "version_card"), HomeCard("a", "version_card", 2)), saved)

        state.startAdjusting("a")
        assertTrue(state.isAdjusting)
        state.removeCard("a")
        assertFalse(state.isAdjusting)
        assertEquals(listOf("a"), removed)
        assertEquals(listOf("b"), saved.map { it.id })
    }

    @Test
    fun `width class follows the occupied fraction`() {
        assertEquals(HomeCardWidth.EXTRA_LARGE, HomeCardWidth.of(span = 1, columns = 1))
        assertEquals(HomeCardWidth.MEDIUM, HomeCardWidth.of(span = 1, columns = 2))
        assertEquals(HomeCardWidth.SMALL, HomeCardWidth.of(span = 1, columns = 3))
        assertEquals(HomeCardWidth.LARGE, HomeCardWidth.of(span = 2, columns = 3))
        assertEquals(HomeCardWidth.COMPACT, HomeCardWidth.of(span = 1, columns = 6))
    }
}
