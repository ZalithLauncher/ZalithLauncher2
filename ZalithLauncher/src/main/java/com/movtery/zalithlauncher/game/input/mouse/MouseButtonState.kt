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

/** 按键来源能提供的信息。部分设备把右键和后侧键都报告为没有扫描码的 BACK。 */
internal enum class MouseKey(val button: Int) {
    PRIMARY(MotionEvent.BUTTON_PRIMARY),
    SECONDARY(MotionEvent.BUTTON_SECONDARY),
    BACK(MotionEvent.BUTTON_BACK),
    FORWARD(MotionEvent.BUTTON_FORWARD),
    BACK_OR_RIGHT(MotionEvent.BUTTON_BACK)
}

/**
 * 所有入口在主线程共用的实体鼠标按键状态。每个设备独立维护按键，
 * 游戏只收到第一个设备按下和最后一个设备松开的通知。
 */
internal class MouseButtonState(private val send: (button: Int, pressed: Boolean) -> Unit) {
    private class Device {
        private var motion = 0
        private var keys = 0

        // 同一设备可以同时报告带侧键扫描码的 BACK 和无扫描码的 BACK。
        // 分开保存各自按下时的映射，最后才与真实右键合并。
        private var sideKey = 0
        private var backKey = 0
        private var unpairedBack = 0
        private var requireBackKeyUp = false

        val held: Int
            get() = (motion and MotionEvent.BUTTON_BACK.inv()) or keys or sideKey or backKey or unpairedBack

        fun applyKey(key: MouseKey, pressed: Boolean, fallback: Int) {
            val button = key.button
            if (button == MotionEvent.BUTTON_BACK) {
                onBackKey(key, pressed, fallback)
            } else if (pressed) {
                keys = keys or button
            } else {
                // 同一次操作的另一条释放事件可能被系统拦截。
                if (keys and button != 0) motion = motion and button.inv()
                keys = keys and button.inv()
            }
        }

        private fun onBackKey(key: MouseKey, pressed: Boolean, fallback: Int) {
            val scanned = key == MouseKey.BACK
            val current = if (scanned) sideKey else backKey
            if (pressed == (current != 0)) return

            val mapped = when {
                !pressed -> 0
                // 同一次按压若先收到了 MotionEvent，沿用已经发出的按键。
                unpairedBack != 0 -> unpairedBack
                scanned -> MotionEvent.BUTTON_BACK
                else -> fallback
            }
            if (scanned) sideKey = mapped else backKey = mapped
            // 两个 BACK 重叠时，MotionEvent 只有一个状态位，直到两者都抬起前以各自的 KeyUp 为准。
            if (sideKey != 0 && backKey != 0) requireBackKeyUp = true
            if (sideKey == 0 && backKey == 0) requireBackKeyUp = false
            unpairedBack = 0
            if (!pressed) motion = motion and MotionEvent.BUTTON_BACK.inv()
        }

        fun applyMotion(snapshot: Int, pressed: Int, released: Int, fallback: Int) {
            // 部分系统只在 actionButton 上指定变化的按键，其他键仍可能按住。
            motion = when {
                pressed != 0 -> motion or snapshot or pressed
                released != 0 -> (motion or snapshot) and released.inv()
                else -> snapshot
            }
            if (released != 0) {
                keys = keys and released.inv()
                // 即使没有收到配对的 BUTTON_PRESS，明确的 RELEASE 也可以代替丢失的 KeyUp。
                if (released and MotionEvent.BUTTON_BACK != 0 && !requireBackKeyUp) {
                    sideKey = 0
                    backKey = 0
                }
            }
            if (motion and MotionEvent.BUTTON_BACK == 0) {
                unpairedBack = 0
            } else if (sideKey == 0 && backKey == 0 && unpairedBack == 0) {
                unpairedBack = fallback
            }
        }
    }

    private val devices = mutableMapOf<Int, Device>()
    private var held = 0

    /** 只影响下一次按压，切换设置不会打断正在进行的拖动。 */
    var rightClickCompatibility = false

    private val fallbackBack: Int
        get() = if (rightClickCompatibility) MotionEvent.BUTTON_SECONDARY else MotionEvent.BUTTON_BACK

    fun onEvent(action: Int, actionButton: Int, buttonState: Int, deviceId: Int = 0) {
        if (action == MotionEvent.ACTION_CANCEL) {
            removeDevice(deviceId)
            return
        }

        val snapshot = buttonState and SUPPORTED_BUTTONS
        val button = actionButton and SUPPORTED_BUTTONS
        val pressed = if (action == MotionEvent.ACTION_BUTTON_PRESS) button else 0
        val released = if (action == MotionEvent.ACTION_BUTTON_RELEASE) button else 0
        val canPress = action != MotionEvent.ACTION_BUTTON_RELEASE && (snapshot or pressed) != 0
        update(deviceId, canPress) { applyMotion(snapshot, pressed, released, fallbackBack) }
    }

    /** 导航按键可以单独出现，移动事件的 buttonState 可能一直为零。 */
    fun onKey(deviceId: Int, key: MouseKey, pressed: Boolean) {
        update(deviceId, canPress = pressed) { applyKey(key, pressed, fallbackBack) }
    }

    private inline fun update(
        deviceId: Int,
        canPress: Boolean,
        change: Device.() -> Unit
    ) {
        val device = devices[deviceId] ?: run {
            if (!canPress) return
            Device().also { devices[deviceId] = it }
        }
        val before = device.held
        device.change()
        if (before != device.held) dispatchChanges()
    }

    fun removeDevice(deviceId: Int) {
        if (devices.remove(deviceId) != null) dispatchChanges()
    }

    fun reset() {
        devices.clear()
        dispatchChanges()
    }

    private fun dispatchChanges() {
        var current = 0
        for (device in devices.values) current = current or device.held

        var changed = held xor current
        held = current
        while (changed != 0) {
            val button = changed.takeLowestOneBit()
            send(button, current and button != 0)
            changed = changed xor button
        }
    }

    private companion object {
        const val SUPPORTED_BUTTONS = MotionEvent.BUTTON_PRIMARY or MotionEvent.BUTTON_SECONDARY or
            MotionEvent.BUTTON_TERTIARY or MotionEvent.BUTTON_BACK or MotionEvent.BUTTON_FORWARD
    }
}
