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
import androidx.compose.ui.geometry.Offset
import com.movtery.inputmap.keycodes.LwjglGlfwKeycode
import com.movtery.zalithlauncher.utils.GameDisplayLayout
import org.lwjgl.glfw.CallbackBridge

/** 游戏侧的鼠标输出 */
internal interface GameMouseOutput {
    fun button(code: Int, pressed: Boolean)
    fun position(x: Float, y: Float)
    fun delta(x: Float, y: Float)
    fun scroll(horizontal: Double, vertical: Double)
}

internal object BridgeMouseOutput : GameMouseOutput {
    override fun button(code: Int, pressed: Boolean) = CallbackBridge.sendMouseButton(code, pressed)
    override fun position(x: Float, y: Float) = CallbackBridge.sendCursorPos(x, y)
    override fun delta(x: Float, y: Float) = CallbackBridge.sendCursorDelta(x, y)
    override fun scroll(horizontal: Double, vertical: Double) = CallbackBridge.sendScroll(horizontal, vertical)
}

/** 把 Android 的鼠标输入转成游戏侧的按键、光标与滚轮事件 */
internal class MouseInputProcessor(private val output: GameMouseOutput) {
    val buttons = MouseButtonState(::sendButton)

    fun sendButton(button: Int, pressed: Boolean) {
        val code = when (button) {
            MotionEvent.BUTTON_PRIMARY -> LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_LEFT
            MotionEvent.BUTTON_SECONDARY, MotionEvent.BUTTON_STYLUS_SECONDARY -> LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_RIGHT
            MotionEvent.BUTTON_TERTIARY -> LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_MIDDLE
            MotionEvent.BUTTON_BACK -> LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_4
            MotionEvent.BUTTON_FORWARD -> LwjglGlfwKeycode.GLFW_MOUSE_BUTTON_5
            else -> return
        }
        output.button(code.toInt(), pressed)
    }

    fun moveTo(position: Offset, layout: GameDisplayLayout) {
        // 显示尺寸未就绪时无法换算坐标
        if (layout.displaySize.width == 0 || layout.displaySize.height == 0) return
        val gamePosition = layout.mapToGame(position)
        output.position(gamePosition.x, gamePosition.y)
    }

    fun moveBy(delta: Offset, sensitivity: Float) {
        output.delta(delta.x * sensitivity, delta.y * sensitivity)
    }

    fun scroll(offset: Offset) {
        output.scroll(offset.x.toDouble(), offset.y.toDouble())
    }
}
