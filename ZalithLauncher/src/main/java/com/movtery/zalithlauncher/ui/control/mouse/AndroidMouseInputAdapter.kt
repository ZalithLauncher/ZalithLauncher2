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

/**
 * 判断一条按键事件是不是鼠标键，是则返回对应的键，否则返回 null，
 * 只认 BACK 和 FORWARD 两个键码
 * @param source 事件的来源
 * @param deviceSources 事件来源不是鼠标时，用设备的来源补判
 * @param keyCode 事件的键码
 * @param scanCode 事件的扫描码，为 0 时分不出右键和后侧键
 */
internal fun mouseKeyButton(source: Int, deviceSources: Int, keyCode: Int, scanCode: Int): MouseKey? {
    if (keyCode != KeyEvent.KEYCODE_BACK && keyCode != KeyEvent.KEYCODE_FORWARD) return null
    if (!source.isMouseSource()) {
        // 有些系统给鼠标的导航键打的是键盘来源，这时要求设备本身是鼠标
        if (!deviceSources.isMouseSource()) return null
        // 手柄、方向键和摇杆也会报 BACK，排除
        if (source and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            source and InputDevice.SOURCE_DPAD == InputDevice.SOURCE_DPAD ||
            source and InputDevice.SOURCE_CLASS_JOYSTICK != 0
        ) return null
        // 带了扫描码却不是鼠标键的，是键盘按键
        if (scanCode != 0 && scanCode !in BTN_SIDE..BTN_BACK && scanCode != BTN_RIGHT) return null
    }
    return when (scanCode) {
        BTN_RIGHT -> MouseKey.SECONDARY
        BTN_SIDE, BTN_BACK -> MouseKey.BACK
        BTN_EXTRA, BTN_FORWARD -> MouseKey.FORWARD
        // 没有扫描码时无法区分，BACK 交给兼容模式决定
        else -> if (keyCode == KeyEvent.KEYCODE_BACK) MouseKey.BACK_OR_RIGHT else MouseKey.FORWARD
    }
}

/**
 * 把窗口收到的鼠标、触控笔事件写入按键状态
 * @param buttons 共享的实体鼠标按键状态
 * @param onMouse 收到鼠标事件时的通知
 * @param positionForPress 未捕获时独立的按下事件是否落在本层，参数为窗口内坐标
 */
internal class AndroidMouseInputAdapter(
    private val buttons: CapturedMouseButtons,
    private val onMouse: () -> Unit = {},
    private val positionForPress: (x: Float, y: Float) -> Boolean = { _, _ -> true }
) {
    /** 当前手势被其他控件消费的设备，这期间它们的独立按键事件不交给本层 */
    private val outsideGame = mutableSetOf<Int>()

    /**
     * 包一层窗口的触摸分发，记下被其他控件消费的鼠标手势
     * 标记只在一次按下到抬起之间有效
     */
    inline fun dispatchWindowTouch(event: MotionEvent, dispatch: () -> Boolean): Boolean {
        val action = event.actionMasked
        if (action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_UP &&
            action != MotionEvent.ACTION_CANCEL
        ) return dispatch()
        if (!event.source.isMouseSource()) return dispatch()

        // 先标记再分发；按下若到达本层，onButtons 会在分发过程中把标记清掉
        val id = event.deviceId
        if (action == MotionEvent.ACTION_DOWN) outsideGame.add(id)
        val handled = dispatch()
        if (!handled || action != MotionEvent.ACTION_DOWN) outsideGame.remove(id)
        return handled
    }

    /** 处理鼠标侧键的按键事件，已处理时返回 true */
    fun onKey(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK && event.keyCode != KeyEvent.KEYCODE_FORWARD) return false
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return false
        val key = mouseKeyButton(event.source, event.device?.sources ?: 0, event.keyCode, event.scanCode)
            ?: return false
        val pressed = event.action == KeyEvent.ACTION_DOWN
        // 长按产生的重复事件不转发
        if (pressed && event.repeatCount > 0) return true
        if (pressed) onMouse()
        buttons.onKey(event.deviceId, key, pressed)
        return true
    }

    /**
     * 处理单独以通用运动事件到达的鼠标按下、松开
     * 指针未捕获时，这类事件不一定进入 Compose 的指针管道，要在窗口层接住
     */
    fun onGenericMotion(event: MotionEvent): Boolean {
        val action = event.actionMasked
        if (action != MotionEvent.ACTION_BUTTON_PRESS && action != MotionEvent.ACTION_BUTTON_RELEASE) return false
        if (!event.source.isMouseSource() || event.deviceId in outsideGame) return false
        when (event.actionButton) {
            MotionEvent.BUTTON_PRIMARY, MotionEvent.BUTTON_SECONDARY, MotionEvent.BUTTON_TERTIARY,
            MotionEvent.BUTTON_BACK, MotionEvent.BUTTON_FORWARD -> Unit
            else -> return false
        }

        // 松开不看位置：拖出本层后，之前按下的键也要能松开
        if (action == MotionEvent.ACTION_BUTTON_PRESS && event.isFromSource(InputDevice.SOURCE_MOUSE) &&
            !positionForPress(event.x, event.y)
        ) return false

        onMouse()
        onButtons(event)
        return true
    }

    fun onButtons(event: MotionEvent) {
        // 按下到达本层，说明这次手势没有被其他控件消费
        if (event.actionMasked == MotionEvent.ACTION_DOWN) outsideGame.remove(event.deviceId)
        buttons.onEvent(event.actionMasked, event.actionButton, event.buttonState, deviceId = event.deviceId)
    }

    fun onStylus(event: MotionEvent) {
        // 触控笔的侧键当作鼠标右键
        val state = if (event.isButtonPressed(MotionEvent.BUTTON_STYLUS_SECONDARY)) {
            event.buttonState or MotionEvent.BUTTON_SECONDARY
        } else event.buttonState
        buttons.onEvent(event.actionMasked, event.actionButton, state, deviceId = event.deviceId)
        // 笔尖接触屏幕当作左键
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
    // 设备没有声明相对轴时，看事件里有没有出现非零的相对轴值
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
