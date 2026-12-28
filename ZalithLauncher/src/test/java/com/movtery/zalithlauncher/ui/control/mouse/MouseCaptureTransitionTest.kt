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

package com.movtery.zalithlauncher.ui.control.mouse

import org.junit.Assert.assertEquals
import org.junit.Test

class MouseCaptureTransitionTest {
    @Test
    fun `主动释放确认晚于重新请求时保留按键并立即重捕`() {
        assertEquals(
            MouseCaptureTransition(
                expectedRelease = true,
                resetButtons = false,
                recaptureImmediately = true
            ),
            resolveMouseCaptureTransition(
                captured = false,
                captureRequested = true,
                enabled = true,
                selfReleasePending = true
            )
        )
    }

    @Test
    fun `意外丢失捕获仍释放按键并走退避重试`() {
        assertEquals(
            MouseCaptureTransition(
                expectedRelease = false,
                resetButtons = true,
                recaptureImmediately = false
            ),
            resolveMouseCaptureTransition(
                captured = false,
                captureRequested = true,
                enabled = true,
                selfReleasePending = false
            )
        )
    }

    @Test
    fun `正常 GUI 释放保留按键且不重捕`() {
        assertEquals(
            MouseCaptureTransition(
                expectedRelease = true,
                resetButtons = false,
                recaptureImmediately = false
            ),
            resolveMouseCaptureTransition(
                captured = false,
                captureRequested = false,
                enabled = true,
                selfReleasePending = true
            )
        )
    }

    @Test
    fun `输入禁用时不立即重捕`() {
        assertEquals(
            MouseCaptureTransition(
                expectedRelease = true,
                resetButtons = false,
                recaptureImmediately = false
            ),
            resolveMouseCaptureTransition(
                captured = false,
                captureRequested = true,
                enabled = false,
                selfReleasePending = true
            )
        )
    }
}
