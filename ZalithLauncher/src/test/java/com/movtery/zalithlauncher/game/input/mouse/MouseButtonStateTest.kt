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

package com.movtery.zalithlauncher.game.input.mouse

import android.view.MotionEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class MouseButtonStateTest {
    private val sent = mutableListOf<Pair<Int, Boolean>>()

    private fun newState(compat: Boolean = false): MouseButtonState =
        MouseButtonState { button, pressed -> sent.add(button to pressed) }
            .also { it.rightClickCompatibility = compat }

    /** 断言自上一条用例以来游戏侧收到的事件序列，并清空。 */
    private fun assertSent(vararg events: Pair<Int, Boolean>) {
        assertEquals(events.toList(), sent)
        sent.clear()
    }

    private fun MouseButtonState.press(button: Int, buttonState: Int = button) {
        onEvent(MotionEvent.ACTION_BUTTON_PRESS, button, buttonState)
    }

    private fun MouseButtonState.release(button: Int, buttonState: Int = 0) {
        onEvent(MotionEvent.ACTION_BUTTON_RELEASE, button, buttonState)
    }

    private fun MouseButtonState.move(buttons: Int) {
        onEvent(MotionEvent.ACTION_HOVER_MOVE, 0, buttons)
    }

    @Test
    fun `快照通道的按下与抬起`() {
        val state = newState()
        state.move(MotionEvent.BUTTON_PRIMARY)
        assertSent(MotionEvent.BUTTON_PRIMARY to true)
        state.move(0)
        assertSent(MotionEvent.BUTTON_PRIMARY to false)
    }

    @Test
    fun `显式按下不依赖 buttonState 回显`() {
        val state = newState()
        state.press(MotionEvent.BUTTON_SECONDARY, buttonState = 0)
        assertSent(MotionEvent.BUTTON_SECONDARY to true)
        state.release(MotionEvent.BUTTON_SECONDARY)
        assertSent(MotionEvent.BUTTON_SECONDARY to false)
    }

    @Test
    fun `无扫描码 BACK 的映射跟随兼容模式`() {
        val state = newState(compat = true)
        state.onKey(0, MouseKey.BACK_OR_RIGHT, true)
        assertSent(MotionEvent.BUTTON_SECONDARY to true)
        state.onKey(0, MouseKey.BACK_OR_RIGHT, false)
        assertSent(MotionEvent.BUTTON_SECONDARY to false)

        state.rightClickCompatibility = false
        state.onKey(0, MouseKey.BACK_OR_RIGHT, true)
        assertSent(MotionEvent.BUTTON_BACK to true)
    }

    @Test
    fun `带扫描码侧键固定映射为鼠标 4`() {
        val state = newState(compat = true)
        state.onKey(0, MouseKey.BACK, true)
        assertSent(MotionEvent.BUTTON_BACK to true)
        state.onKey(0, MouseKey.BACK, false)
        assertSent(MotionEvent.BUTTON_BACK to false)
    }

    /** 回归：显式按下通道的持有必须能被按键释放清除。 */
    @Test
    fun `按键释放清除显式按下通道的持有`() {
        val state = newState()
        state.press(MotionEvent.BUTTON_SECONDARY)
        assertSent(MotionEvent.BUTTON_SECONDARY to true)
        state.onKey(0, MouseKey.SECONDARY, false)
        assertSent(MotionEvent.BUTTON_SECONDARY to false)
    }

    /** 回归：快照通道按下 BACK 后，无扫描码的按键抬起必须清除持有。 */
    @Test
    fun `按键抬起清除快照通道的 BACK 持有`() {
        val state = newState(compat = true)
        state.move(MotionEvent.BUTTON_BACK)
        assertSent(MotionEvent.BUTTON_SECONDARY to true)
        state.onKey(0, MouseKey.BACK_OR_RIGHT, false)
        assertSent(MotionEvent.BUTTON_SECONDARY to false)
    }

    @Test
    fun `按键按下沿用先到快照持有已发送的映射`() {
        val state = newState(compat = true)
        state.move(MotionEvent.BUTTON_BACK)
        assertSent(MotionEvent.BUTTON_SECONDARY to true)
        // 扫描码侧键按下：沿用右键映射，不再多发鼠标 4。
        state.onKey(0, MouseKey.BACK, true)
        assertSent()
        state.onKey(0, MouseKey.BACK, false)
        assertSent(MotionEvent.BUTTON_SECONDARY to false)
    }

    @Test
    fun `两路按键 BACK 重叠时 RELEASE 等待各自的抬起`() {
        val state = newState(compat = true)
        state.onKey(0, MouseKey.BACK, true)
        assertSent(MotionEvent.BUTTON_BACK to true)
        state.onKey(0, MouseKey.BACK_OR_RIGHT, true)
        assertSent(MotionEvent.BUTTON_SECONDARY to true)
        state.release(MotionEvent.BUTTON_BACK)
        assertSent()
        state.onKey(0, MouseKey.BACK, false)
        assertSent(MotionEvent.BUTTON_BACK to false)
        state.onKey(0, MouseKey.BACK_OR_RIGHT, false)
        assertSent(MotionEvent.BUTTON_SECONDARY to false)
    }

    @Test
    fun `显式 RELEASE 替代丢失的按键抬起`() {
        val state = newState()
        state.onKey(0, MouseKey.BACK_OR_RIGHT, true)
        assertSent(MotionEvent.BUTTON_BACK to true)
        state.release(MotionEvent.BUTTON_BACK)
        assertSent(MotionEvent.BUTTON_BACK to false)
    }

    @Test
    fun `显式通道持有不受快照清空影响`() {
        val state = newState()
        state.press(MotionEvent.BUTTON_PRIMARY)
        state.press(MotionEvent.BUTTON_SECONDARY, buttonState = MotionEvent.BUTTON_PRIMARY)
        assertSent(MotionEvent.BUTTON_PRIMARY to true, MotionEvent.BUTTON_SECONDARY to true)
        state.move(0)
        assertSent()
        state.release(MotionEvent.BUTTON_PRIMARY)
        assertSent(MotionEvent.BUTTON_PRIMARY to false)
        state.release(MotionEvent.BUTTON_SECONDARY)
        assertSent(MotionEvent.BUTTON_SECONDARY to false)
    }

    @Test
    fun `按键通道持有不受快照清空影响`() {
        val state = newState()
        state.onKey(0, MouseKey.PRIMARY, true)
        assertSent(MotionEvent.BUTTON_PRIMARY to true)
        state.move(0)
        assertSent()
        state.onKey(0, MouseKey.PRIMARY, false)
        assertSent(MotionEvent.BUTTON_PRIMARY to false)
    }

    @Test
    fun `快照消失时逐键位释放`() {
        val state = newState()
        state.move(MotionEvent.BUTTON_PRIMARY or MotionEvent.BUTTON_SECONDARY)
        assertSent(MotionEvent.BUTTON_PRIMARY to true, MotionEvent.BUTTON_SECONDARY to true)
        state.move(MotionEvent.BUTTON_SECONDARY)
        assertSent(MotionEvent.BUTTON_PRIMARY to false)
        state.move(0)
        assertSent(MotionEvent.BUTTON_SECONDARY to false)
    }

    @Test
    fun `RELEASE 事件的旧快照不重建刚释放的键位`() {
        val state = newState()
        state.press(MotionEvent.BUTTON_PRIMARY)
        assertSent(MotionEvent.BUTTON_PRIMARY to true)
        state.release(MotionEvent.BUTTON_PRIMARY, buttonState = MotionEvent.BUTTON_PRIMARY)
        assertSent(MotionEvent.BUTTON_PRIMARY to false)
    }

    @Test
    fun `切换兼容模式不打断进行中的按住`() {
        val state = newState()
        state.onKey(0, MouseKey.BACK_OR_RIGHT, true)
        assertSent(MotionEvent.BUTTON_BACK to true)
        state.rightClickCompatibility = true
        state.onKey(0, MouseKey.BACK_OR_RIGHT, false)
        assertSent(MotionEvent.BUTTON_BACK to false)
        state.onKey(0, MouseKey.BACK_OR_RIGHT, true)
        assertSent(MotionEvent.BUTTON_SECONDARY to true)
    }

    @Test
    fun `多设备的按键合并后统一发送`() {
        val state = newState()
        state.onEvent(MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.BUTTON_PRIMARY, MotionEvent.BUTTON_PRIMARY, deviceId = 1)
        assertSent(MotionEvent.BUTTON_PRIMARY to true)
        state.onEvent(MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.BUTTON_PRIMARY, MotionEvent.BUTTON_PRIMARY, deviceId = 2)
        assertSent()
        state.onEvent(MotionEvent.ACTION_BUTTON_RELEASE, MotionEvent.BUTTON_PRIMARY, 0, deviceId = 1)
        assertSent()
        state.onEvent(MotionEvent.ACTION_BUTTON_RELEASE, MotionEvent.BUTTON_PRIMARY, 0, deviceId = 2)
        assertSent(MotionEvent.BUTTON_PRIMARY to false)
    }

    @Test
    fun `CANCEL 清除设备持有`() {
        val state = newState()
        state.onEvent(MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.BUTTON_PRIMARY, MotionEvent.BUTTON_PRIMARY, deviceId = 1)
        assertSent(MotionEvent.BUTTON_PRIMARY to true)
        state.onEvent(MotionEvent.ACTION_CANCEL, 0, 0, deviceId = 1)
        assertSent(MotionEvent.BUTTON_PRIMARY to false)
    }

    @Test
    fun `reset 释放全部持有`() {
        val state = newState()
        state.press(MotionEvent.BUTTON_PRIMARY)
        state.onKey(0, MouseKey.BACK_OR_RIGHT, true)
        assertSent(MotionEvent.BUTTON_PRIMARY to true, MotionEvent.BUTTON_BACK to true)
        state.reset()
        assertSent(
            MotionEvent.BUTTON_PRIMARY to false,
            MotionEvent.BUTTON_BACK to false
        )
    }
}
