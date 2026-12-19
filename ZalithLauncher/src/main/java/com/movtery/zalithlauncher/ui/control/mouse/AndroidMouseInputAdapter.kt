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

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import com.movtery.zalithlauncher.game.input.mouse.MouseButtonState
import com.movtery.zalithlauncher.game.input.mouse.MouseKey
import com.movtery.zalithlauncher.game.input.mouse.MouseMotionMapper

internal typealias CapturedMouseButtons = MouseButtonState

// Linux include/uapi/linux/input-event-codes.h 中的 BTN_*，对应 KeyEvent.scanCode。
private const val BTN_RIGHT = 0x111
private const val BTN_SIDE = 0x113
private const val BTN_EXTRA = 0x114
private const val BTN_FORWARD = 0x115
private const val BTN_BACK = 0x116

internal fun Int.isMouseSource(): Boolean =
    this and InputDevice.SOURCE_MOUSE == InputDevice.SOURCE_MOUSE ||
        this and InputDevice.SOURCE_MOUSE_RELATIVE == InputDevice.SOURCE_MOUSE_RELATIVE

/** 部分系统用键盘来源上报鼠标导航键。仅在设备和扫描码都符合时接受该回退路径。 */
internal fun mouseKeyButton(source: Int, deviceSources: Int, keyCode: Int, scanCode: Int): MouseKey? {
    if (keyCode != KeyEvent.KEYCODE_BACK && keyCode != KeyEvent.KEYCODE_FORWARD) return null
    if (!source.isMouseSource()) {
        if (!deviceSources.isMouseSource()) return null
        if (source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            source and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD ||
            source and InputDevice.SOURCE_CLASS_JOYSTICK != 0
        ) return null
        if (scanCode != 0 && scanCode !in BTN_SIDE..BTN_BACK && scanCode != BTN_RIGHT) return null
    }
    return when (scanCode) {
        BTN_RIGHT -> MouseKey.SECONDARY
        BTN_SIDE, BTN_BACK -> MouseKey.BACK
        BTN_EXTRA, BTN_FORWARD -> MouseKey.FORWARD
        else -> if (keyCode == KeyEvent.KEYCODE_BACK) MouseKey.BACK_OR_RIGHT else MouseKey.FORWARD
    }
}

/** 只读取当前回调内的 Android 事件，按键状态和兼容策略由游戏会话持有。 */
internal class AndroidMouseInputAdapter(
    private val buttons: CapturedMouseButtons,
    private val onMouse: () -> Unit = {},
    private val positionForPress: (x: Float, y: Float) -> Boolean = { _, _ -> true }
) {
    private val outsideGame = mutableSetOf<Int>()

    /** 只有其他控件消费的鼠标手势才需要屏蔽后续的独立按键事件。 */
    inline fun dispatchWindowTouch(event: MotionEvent, dispatch: () -> Boolean): Boolean {
        val action = event.actionMasked
        if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_UP &&
            action != MotionEvent.ACTION_CANCEL
        ) return dispatch()
        if (!event.source.isMouseSource()) return dispatch()

        // 分发期间命中游戏鼠标层时，onButtons 会移除标记。
        val id = event.deviceId
        if (action == MotionEvent.ACTION_DOWN) outsideGame.add(id)
        val handled = dispatch()
        if (!handled || action != MotionEvent.ACTION_DOWN) outsideGame.remove(id)
        return handled
    }

    fun onKey(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK && event.keyCode != KeyEvent.KEYCODE_FORWARD) return false
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return false
        val key = mouseKeyButton(event.source, event.device?.sources ?: 0, event.keyCode, event.scanCode)
            ?: return false
        val pressed = event.action == KeyEvent.ACTION_DOWN
        if (pressed && event.repeatCount > 0) return true
        if (pressed) onMouse()
        buttons.onKey(event.deviceId, key, pressed)
        return true
    }

    /** 未捕获时，独立的按键事件不一定能到达 Compose 的触摸回调。 */
    fun onGenericMotion(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action != MotionEvent.ACTION_BUTTON_PRESS && action != MotionEvent.ACTION_BUTTON_RELEASE) return false
        if (!event.source.isMouseSource() || event.deviceId in outsideGame) return false
        when (event.actionButton) {
            MotionEvent.BUTTON_PRIMARY, MotionEvent.BUTTON_SECONDARY, MotionEvent.BUTTON_TERTIARY,
            MotionEvent.BUTTON_BACK, MotionEvent.BUTTON_FORWARD -> Unit
            else -> return false
        }

        // 单独的 PRESS 也需要先定位。拖出游戏区域后仍须接收 RELEASE。
        if (action == MotionEvent.ACTION_BUTTON_PRESS && event.isFromSource(InputDevice.SOURCE_MOUSE) &&
            !positionForPress(event.x, event.y)
        ) return false

        onMouse()
        onButtons(event)
        return true
    }

    fun onButtons(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) outsideGame.remove(event.deviceId)
        buttons.onEvent(event.actionMasked, event.actionButton, event.buttonState, deviceId = event.deviceId)
    }

    fun onStylus(event: MotionEvent) {
        val state = if (event.isButtonPressed(MotionEvent.BUTTON_STYLUS_SECONDARY)) {
            event.buttonState or MotionEvent.BUTTON_SECONDARY
        } else event.buttonState
        buttons.onEvent(event.actionMasked, event.actionButton, state, deviceId = event.deviceId)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                buttons.onKey(event.deviceId, MouseKey.PRIMARY, true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP ->
                buttons.onKey(event.deviceId, MouseKey.PRIMARY, false)
        }
    }

    fun removeDevice(deviceId: Int) {
        outsideGame.remove(deviceId)
        buttons.removeDevice(deviceId)
    }

    fun reset() {
        outsideGame.clear()
        buttons.reset()
    }
}

internal fun MotionEvent.mouseDelta(): Offset {
    val inputDevice = device
    val relativeX = inputDevice?.getMotionRange(MotionEvent.AXIS_RELATIVE_X, source) != null ||
        getAxisValue(MotionEvent.AXIS_RELATIVE_X) != 0f
    val relativeY = inputDevice?.getMotionRange(MotionEvent.AXIS_RELATIVE_Y, source) != null ||
        getAxisValue(MotionEvent.AXIS_RELATIVE_Y) != 0f
    val history = historySize
    return MouseMotionMapper.relativeDelta(history, relativeX, relativeY) { index, axis ->
        if (index == history) getAxisValue(axis) else getHistoricalAxisValue(axis, index)
    }
}

internal fun MotionEvent.mouseScroll() = Offset(
    getAxisValue(MotionEvent.AXIS_HSCROLL),
    getAxisValue(MotionEvent.AXIS_VSCROLL)
)
