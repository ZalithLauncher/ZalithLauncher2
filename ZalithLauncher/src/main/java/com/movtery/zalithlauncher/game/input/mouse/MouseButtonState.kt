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

/** 一个物理键位的持有槽位；BACK 在事件里只有一个状态位，按键事件却按扫描码分成两种。 */
private enum class HoldSlot(val position: Int) {
    PRIMARY(MotionEvent.BUTTON_PRIMARY),
    SECONDARY(MotionEvent.BUTTON_SECONDARY),
    TERTIARY(MotionEvent.BUTTON_TERTIARY),
    FORWARD(MotionEvent.BUTTON_FORWARD),
    BACK_SCANNED(MotionEvent.BUTTON_BACK),
    BACK_UNSCANNED(MotionEvent.BUTTON_BACK)
}

/** 按下事件的三条来源通道；显式通道的持有不参与快照增减的裁决。 */
private enum class HoldOwner { SNAPSHOT, PRESS, KEY }

/**
 * 所有入口在主线程共用的实体鼠标按键状态。每个设备独立维护按键，
 * 游戏只收到第一个设备按下和最后一个设备松开的通知。
 */
internal class MouseButtonState(private val send: (button: Int, pressed: Boolean) -> Unit) {
    private class Device {
        /** 游戏侧正按住的一个键位：已发送的映射按键与它的来源通道。 */
        private class Hold(val button: Int, val owner: HoldOwner)

        private val holds = mutableMapOf<HoldSlot, Hold>()

        val held: Int
            get() {
                var buttons = 0
                for (hold in holds.values) buttons = buttons or hold.button
                return buttons
            }

        fun applyKey(key: MouseKey, pressed: Boolean, fallback: Int) {
            if (key.button == MotionEvent.BUTTON_BACK) {
                val slot = if (key == MouseKey.BACK) HoldSlot.BACK_SCANNED else HoldSlot.BACK_UNSCANNED
                // 扫描码确认是侧键时固定映射；无扫描码的 BACK 由兼容模式决定。
                if (pressed) {
                    pressAsKey(slot, if (key == MouseKey.BACK) MotionEvent.BUTTON_BACK else fallback)
                } else {
                    releaseAsKey(slot)
                }
            } else if (pressed) {
                pressAsKey(slotOf(key.button), key.button)
            } else {
                releaseAsKey(slotOf(key.button))
            }
        }

        fun applyMotion(snapshot: Int, pressed: Int, released: Int, fallback: Int) {
            // 两个按键来源的 BACK 同时按住时，RELEASE 无法裁决是哪一侧抬起，等各自的 KeyUp。
            val bothBackKeys = holds[HoldSlot.BACK_SCANNED]?.owner == HoldOwner.KEY &&
                holds[HoldSlot.BACK_UNSCANNED]?.owner == HoldOwner.KEY
            val explicitRelease = if (bothBackKeys) {
                released and MotionEvent.BUTTON_BACK.inv()
            } else {
                released
            }
            forEachBit(explicitRelease) { position -> removePosition(position) }
            forEachBit(pressed) { position -> ensureHold(position, fallback, HoldOwner.PRESS) }
            forEachBit(snapshot and released.inv()) { position -> ensureHold(position, fallback, HoldOwner.SNAPSHOT) }
            // 部分设备拖动时不回显按住的键：快照只裁决快照通道，显式通道等各自的释放事件。
            if (pressed == 0 && released == 0) {
                for (slot in HoldSlot.entries) {
                    if (snapshot and slot.position == 0 && holds[slot]?.owner == HoldOwner.SNAPSHOT) {
                        holds.remove(slot)
                    }
                }
            }
        }

        /** 按键按下：同一键位上先到的快照持有沿用已发送的映射，并合并进按键槽位。 */
        private fun pressAsKey(slot: HoldSlot, mapped: Int) {
            var button = mapped
            for (other in HoldSlot.entries) {
                val hold = holds[other]
                if (other.position == slot.position && hold != null && hold.owner != HoldOwner.KEY) {
                    button = hold.button
                    holds.remove(other)
                }
            }
            holds[slot] = Hold(button, HoldOwner.KEY)
        }

        /** 按键抬起：清除本槽位，同键位遗留的快照持有一并清除。 */
        private fun releaseAsKey(slot: HoldSlot) {
            holds.remove(slot)
            for (other in HoldSlot.entries) {
                val hold = holds[other]
                if (other.position == slot.position && hold != null && hold.owner != HoldOwner.KEY) {
                    holds.remove(other)
                }
            }
        }

        private fun ensureHold(position: Int, fallback: Int, owner: HoldOwner) {
            if (position == MotionEvent.BUTTON_BACK) {
                if (holds.containsKey(HoldSlot.BACK_SCANNED) || holds.containsKey(HoldSlot.BACK_UNSCANNED)) return
                holds[HoldSlot.BACK_UNSCANNED] = Hold(fallback, owner)
            } else {
                val slot = slotOf(position)
                if (!holds.containsKey(slot)) holds[slot] = Hold(position, owner)
            }
        }

        private fun removePosition(position: Int) {
            for (slot in HoldSlot.entries) {
                if (slot.position == position) holds.remove(slot)
            }
        }

        private fun slotOf(button: Int): HoldSlot = when (button) {
            MotionEvent.BUTTON_PRIMARY -> HoldSlot.PRIMARY
            MotionEvent.BUTTON_SECONDARY -> HoldSlot.SECONDARY
            MotionEvent.BUTTON_TERTIARY -> HoldSlot.TERTIARY
            MotionEvent.BUTTON_FORWARD -> HoldSlot.FORWARD
            else -> HoldSlot.BACK_UNSCANNED
        }

        private inline fun forEachBit(bits: Int, action: (position: Int) -> Unit) {
            var rest = bits and SUPPORTED_BUTTONS
            while (rest != 0) {
                val bit = rest.takeLowestOneBit()
                action(bit)
                rest -= bit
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
