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

/**
 * 以按键事件上报的鼠标键
 * @property button 在 MotionEvent 中对应的按键位
 */
internal enum class MouseKey(val button: Int) {
    PRIMARY(MotionEvent.BUTTON_PRIMARY),
    SECONDARY(MotionEvent.BUTTON_SECONDARY),
    BACK(MotionEvent.BUTTON_BACK),
    FORWARD(MotionEvent.BUTTON_FORWARD),
    /** 没有扫描码的 BACK，可能是右键也可能是后侧键，映射交给兼容模式 */
    BACK_OR_RIGHT(MotionEvent.BUTTON_BACK)
}

/**
 * 设备内按物理键位划分的槽位，BACK 按按键事件带不带扫描码分成两个
 * @property position 槽位在 MotionEvent 中对应的按键位
 */
private enum class HoldSlot(val position: Int) {
    PRIMARY(MotionEvent.BUTTON_PRIMARY),
    SECONDARY(MotionEvent.BUTTON_SECONDARY),
    TERTIARY(MotionEvent.BUTTON_TERTIARY),
    FORWARD(MotionEvent.BUTTON_FORWARD),
    BACK_SCANNED(MotionEvent.BUTTON_BACK),
    BACK_UNSCANNED(MotionEvent.BUTTON_BACK)
}

/** 持有由哪一路事件建立：移动事件自带的按键状态、显式的按下事件、按键事件 */
private enum class HoldOwner {
    SNAPSHOT, PRESS, KEY
}

/**
 * 实体鼠标的按键状态
 * 按设备分别记录按住的键，合并后再发给游戏：任一设备首次按下时发按下，所有设备都松开后才发松开
 * 同一个键可能既以 MotionEvent 又以 KeyEvent 上报，在这里合并成一条持有
 *
 * @param send 按键状态变化时的回调，参数为 MotionEvent 按键位与当前是否按下
 */
internal class MouseButtonState(private val send: (button: Int, pressed: Boolean) -> Unit) {
    private class Device {
        /**
         * 一条按住的键
         * @property button 已经发给游戏的按键，兼容模式下可能与物理键位不同
         * @property owner 建立这条持有的事件路径
         */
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
                // 带扫描码的 BACK 只可能是侧键，固定发 BACK；不带扫描码的用兼容模式的映射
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
            // 两个 BACK 槽都由按键事件持有时，MotionEvent 的松开分不清是哪一个，留给各自的按键抬起去清
            val bothBackKeys = holds[HoldSlot.BACK_SCANNED]?.owner == HoldOwner.KEY &&
                holds[HoldSlot.BACK_UNSCANNED]?.owner == HoldOwner.KEY
            val explicitRelease = if (bothBackKeys) {
                released and MotionEvent.BUTTON_BACK.inv()
            } else {
                released
            }
            forEachBit(explicitRelease) { position -> removePosition(position) }
            forEachBit(pressed) { position -> ensureHold(position, fallback, HoldOwner.PRESS) }
            // 松开事件可能还带着旧的状态位，刚松开的键不再由快照建回来
            forEachBit(snapshot and released.inv()) { position -> ensureHold(position, fallback, HoldOwner.SNAPSHOT) }
            // 不带显式按下、松开的移动事件里，快照缺哪个键就释放哪个快照持有
            // 显式按下和按键事件建立的持有等各自的释放事件，有些设备拖动时不会回显按住的键
            if (pressed == 0 && released == 0) {
                for (slot in HoldSlot.entries) {
                    if (snapshot and slot.position == 0 && holds[slot]?.owner == HoldOwner.SNAPSHOT) {
                        holds.remove(slot)
                    }
                }
            }
        }

        private fun pressAsKey(slot: HoldSlot, mapped: Int) {
            // 这个键位已有 MotionEvent 建立的持有时，接管它并沿用已发出的按键，不再另发一个键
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

        private fun releaseAsKey(slot: HoldSlot) {
            // 同键位上由 MotionEvent 建立的持有也一并清掉，一次按键抬起足以松开这个键
            holds.remove(slot)
            for (other in HoldSlot.entries) {
                val hold = holds[other]
                if (other.position == slot.position && hold != null && hold.owner != HoldOwner.KEY) {
                    holds.remove(other)
                }
            }
        }

        /** 为尚无持有的键位建立持有；已有的不动，映射在建立时确定 */
        private fun ensureHold(position: Int, fallback: Int, owner: HoldOwner) {
            if (position == MotionEvent.BUTTON_BACK) {
                // MotionEvent 的 BACK 不带扫描码，两个 BACK 槽任一有持有都算已按住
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

    /** 没有扫描码的 BACK 键按右键上报，关闭后按 BACK 上报 */
    var rightClickCompatibility = false

    private val fallbackBack: Int
        get() = if (rightClickCompatibility) MotionEvent.BUTTON_SECONDARY else MotionEvent.BUTTON_BACK

    /** 处理 MotionEvent；ACTION_CANCEL 视为该设备的按键全部松开 */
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

    /** 处理 KeyEvent 上报的鼠标键 */
    fun onKey(deviceId: Int, key: MouseKey, pressed: Boolean) {
        update(deviceId, canPress = pressed) { applyKey(key, pressed, fallbackBack) }
    }

    private inline fun update(
        deviceId: Int,
        canPress: Boolean,
        change: Device.() -> Unit
    ) {
        // 只有可能产生按住的事件才为设备建档，陌生设备的松开直接忽略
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
