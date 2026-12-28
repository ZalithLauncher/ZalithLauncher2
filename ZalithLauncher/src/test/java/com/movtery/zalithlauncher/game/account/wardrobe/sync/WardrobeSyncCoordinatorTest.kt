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

package com.movtery.zalithlauncher.game.account.wardrobe.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class WardrobeSyncCoordinatorTest {

    @Test
    fun `successful domain reports synchronized with result`() {
        val outcome = WardrobeSyncCoordinator.runSyncDomain { 42 }
        assertEquals(WardrobeSyncDomainStatus.SYNCHRONIZED, outcome.status)
        assertEquals(42, outcome.result)
        assertNull(outcome.error)
    }

    @Test
    fun `failed domain reports failure with error kept isolated`() {
        val failure = IOException("network down")
        val outcome = WardrobeSyncCoordinator.runSyncDomain { throw failure }
        assertEquals(WardrobeSyncDomainStatus.FAILED, outcome.status)
        assertNull(outcome.result)
        assertEquals(failure, outcome.error)
    }

    @Test
    fun `cancellation propagates instead of being captured`() {
        assertThrows(CancellationException::class.java) {
            WardrobeSyncCoordinator.runSyncDomain {
                throw CancellationException("cancelled")
            }
        }
    }

    @Test
    fun `sync result aggregates independent domain states`() {
        val result = WardrobeSyncResult(
            skins = WardrobeSyncDomainStatus.SYNCHRONIZED,
            capes = WardrobeSyncDomainStatus.FAILED,
            capesError = IOException("capes failed")
        )
        assertEquals(WardrobeSyncDomainStatus.SYNCHRONIZED, result.skins)
        assertEquals(WardrobeSyncDomainStatus.FAILED, result.capes)
        assertNull(result.skinsError)
        assertTrue(result.capesError is IOException)
    }
}
