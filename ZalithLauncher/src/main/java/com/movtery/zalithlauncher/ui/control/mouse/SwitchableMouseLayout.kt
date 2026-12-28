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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.zalithlauncher.bridge.CURSOR_DISABLED
import com.movtery.zalithlauncher.bridge.CURSOR_ENABLED
import com.movtery.zalithlauncher.bridge.ZLBridgeStates
import com.movtery.zalithlauncher.game.input.mouse.MouseButtonState
import com.movtery.zalithlauncher.game.input.mouse.MouseMotionMapper
import com.movtery.zalithlauncher.setting.ControlSettings
import com.movtery.zalithlauncher.setting.enums.MouseControlMode
import com.movtery.zalithlauncher.setting.enums.MouseTouchBlockMode
import com.movtery.zalithlauncher.ui.control.gamepad.GamepadStickCameraListener
import com.movtery.zalithlauncher.viewmodel.GamepadViewModel

/**
 * 鼠标指针抓取模式
 */
typealias CursorMode = Int

/**
 * 可根据指针抓取模式，自切换的虚拟指针模拟层
 * @param cursorMode                当前指针抓取模式
 * @param controlMode               控制模式：SLIDE（滑动控制）、CLICK（点击控制）
 * @param touchBlockMode            半屏触摸阻止模式
 * @param enableMouseClick          是否开启虚拟鼠标点击操作（仅适用于滑动控制）
 * @param longPressTimeoutMillis    长按触发检测时长
 * @param requestPointerCapture     是否使用鼠标抓取方案
 * @param hideMouseInClickMode      是否在鼠标为点击控制模式时，隐藏鼠标指针
 * @param gamepadViewModel          更新手柄状态的ViewModel
 * @param onTouch                   触摸到鼠标层
 * @param onMouse                   实体鼠标交互事件
 * @param onTap                     点击回调
 * @param onCapturedTap             抓取模式点击回调，参数是触摸点在控件内的绝对坐标
 * @param onLongPress               长按开始回调
 * @param onLongPressEnd            长按结束回调
 * @param onCapturedLongPress       抓取模式长按开始回调
 * @param onCapturedLongPressEnd    抓取模式长按结束回调
 * @param onPointerMove             指针移动回调，参数在 SLIDE 模式下是指针位置，CLICK 模式下是手指当前位置
 * @param onCapturedMove            抓取模式指针移动回调，返回滑动偏移量
 * @param onMouseScroll             实体鼠标指针滚轮滑动
 * @param onMouseButton             实体鼠标按键状态变化的回调
 * @param physicalButtons           实体鼠标的按键状态，为 null 时使用局部状态
 * @param isMoveOnlyPointer         指针是否被父级标记为仅可滑动指针
 * @param onOccupiedPointer         占用指针回调
 * @param onReleasePointer          释放指针回调
 * @param enableScrollGesture       是否启用双指滑动滚动手势
 * @param onScrollGesture           双指滑动滚动回调，参数为滚轮滚动的偏移量
 * @param mouseSize                 指针大小
 * @param cursorSensitivity         指针灵敏度（滑动模式生效）
 */
@Composable
internal fun SwitchableMouseLayout(
    modifier: Modifier = Modifier,
    screenSize: IntSize,
    cursorMode: CursorMode,
    controlMode: MouseControlMode = ControlSettings.mouseControlMode.state,
    touchBlockMode: MouseTouchBlockMode = ControlSettings.mouseTouchBlockMode.state,
    enableMouseClick: Boolean = ControlSettings.enableMouseClick.state,
    longPressTimeoutMillis: Long = ControlSettings.mouseLongPressDelay.state.toLong(),
    requestPointerCapture: Boolean = !ControlSettings.physicalMouseMode.state,
    hideMouseInClickMode: Boolean = ControlSettings.hideMouse.state,
    gamepadViewModel: GamepadViewModel? = null,
    onTouch: () -> Unit = {},
    onMouse: () -> Unit = {},
    onTap: (Offset) -> Unit = {},
    onCapturedTap: (Offset) -> Unit = {},
    onLongPress: () -> Unit = {},
    onLongPressEnd: () -> Unit = {},
    onCapturedLongPress: () -> Unit = {},
    onCapturedLongPressEnd: () -> Unit = {},
    onPointerMove: (Offset) -> Unit = {},
    onCapturedMove: (Offset) -> Unit = {},
    onMouseScroll: (Offset) -> Unit = {},
    onMouseButton: (button: Int, pressed: Boolean) -> Unit = { _, _ -> },
    physicalButtons: MouseButtonState? = null,
    isMoveOnlyPointer: (PointerId) -> Boolean = { false },
    onOccupiedPointer: (PointerId) -> Unit = {},
    onReleasePointer: (PointerId) -> Unit = {},
    enableScrollGesture: Boolean = false,
    onScrollGesture: (Offset) -> Unit = {},
    mouseSize: Dp = ControlSettings.mouseSize.state.dp,
    cursorSensitivity: Int = ControlSettings.cursorSensitivity.state,
    gamepadCursorSensitivity: Int = ControlSettings.gamepadCursorSensitivity.state,
    gamepadCameraSensitivity: Int = ControlSettings.gamepadCameraSensitivity.state
) {
    val screenWidth: Float = screenSize.width.toFloat()
    val screenHeight: Float = screenSize.height.toFloat()
    val centerPos = Offset(screenWidth / 2f, screenHeight / 2f)

    val speedFactor = remember(cursorSensitivity) { cursorSensitivity / 100f }
    val gamepadCursorSpeedFactor = remember(gamepadCursorSensitivity) { 19f * (gamepadCursorSensitivity / 100f) }
    val gamepadCameraSpeedFactor = remember(gamepadCameraSensitivity) { 18f * (gamepadCameraSensitivity / 100f) }

    val lastVirtualMousePos = remember { object { var value: Offset? = null } }

    val capture = rememberMouseCapture()
    val mouseState by capture.state.collectAsStateWithLifecycle()
    val gameGrabbing = cursorMode == CURSOR_DISABLED
    val textInputActive = rememberTextInputActive()
    val capturePointer = gameGrabbing || (requestPointerCapture && !textInputActive)

    var isPhysicalMouseMode by remember(mouseState.connected, requestPointerCapture) {
        mutableStateOf(mouseState.connected && !requestPointerCapture)
    }
    var showMousePointer by remember { mutableStateOf(false) }
    fun updateMousePointer(show: Boolean) {
        showMousePointer = show
    }
    LaunchedEffect(cursorMode, controlMode, hideMouseInClickMode, mouseState, requestPointerCapture) {
        val visible = mouseState.showVirtualPointer(isPhysicalMouseMode, controlMode, hideMouseInClickMode)
        updateMousePointer(cursorMode == CURSOR_ENABLED && visible)
    }

    fun updatePointerPos(pos: Offset) {
        lastVirtualMousePos.value = pos
        onPointerMove(pos)
    }
    var pointerPosition by remember {
        mutableStateOf(centerPos)
    }
    LaunchedEffect(gameGrabbing) {
        val pos = lastVirtualMousePos.value?.takeIf {
            //如果当前正在使用物理鼠标，则使用上次虚拟鼠标的位置
            //否则默认将鼠标放到屏幕正中心
            isPhysicalMouseMode
        } ?: centerPos
        if (!gameGrabbing) updatePointerPos(pos)
        pointerPosition = pos
    }

    gamepadViewModel?.let { viewModel ->
        GamepadStickCameraListener(
            gamepadViewModel = viewModel,
            isGrabbing = gameGrabbing,
            onOffsetEvent = { offset ->
                if (gameGrabbing) {
                    updateMousePointer(false)
                    onCapturedMove(
                        Offset(
                            x = offset.x * gamepadCameraSpeedFactor,
                            y = offset.y * gamepadCameraSpeedFactor
                        )
                    )
                } else {
                    updateMousePointer(true)
                    val newOffset = Offset(
                        x = (pointerPosition.x + (offset.x * gamepadCursorSpeedFactor)).coerceIn(0f, screenWidth),
                        y = (pointerPosition.y + (offset.y * gamepadCursorSpeedFactor)).coerceIn(0f, screenHeight)
                    )
                    pointerPosition = newOffset
                    updatePointerPos(newOffset)
                }
            }
        )
    }

    Box(modifier = modifier) {
        val cursorShape by ZLBridgeStates.cursorShape.collectAsStateWithLifecycle()

        if (showMousePointer) {
            MousePointer(
                modifier = Modifier.mouseFixedPosition(
                    mouseSize = mouseSize,
                    cursorShape = cursorShape,
                    pointerPosition = pointerPosition
                ),
                cursorShape = cursorShape,
                mouseSize = mouseSize,
                mouseFile = getMouseFile(cursorShape),
            )
        }

        TouchpadLayout(
            capture = capture,
            physicalButtons = physicalButtons,
            modifier = Modifier.fillMaxSize(),
            controlMode = if (cursorMode == CURSOR_ENABLED) {
                controlMode
            } else {
                //捕获模式下，只有滑动控制模式才能获取到滑动偏移量
                MouseControlMode.SLIDE
            },
            touchBlockMode = touchBlockMode,
            cursorMode = cursorMode,
            enableMouseClick = enableMouseClick,
            longPressTimeoutMillis = longPressTimeoutMillis,
            requestPointerCapture = capturePointer,
            pointerIcon = cursorShape.composeIcon,
            onTouch = {
                onTouch()
                isPhysicalMouseMode = false
            },
            onMouse = {
                onMouse()
                isPhysicalMouseMode = !requestPointerCapture
            },
            onTap = { fingerPos ->
                when (cursorMode) {
                    CURSOR_DISABLED -> {
                        onCapturedTap(fingerPos)
                    }
                    CURSOR_ENABLED -> {
                        onTap(
                            if (controlMode == MouseControlMode.CLICK) {
                                updateMousePointer(!gameGrabbing && !hideMouseInClickMode)
                                //当前手指的绝对坐标
                                pointerPosition = fingerPos
                                fingerPos
                            } else {
                                pointerPosition
                            }
                        )
                    }
                }
            },
            onLongPress = {
                when (cursorMode) {
                    CURSOR_DISABLED -> {
                        onCapturedLongPress()
                    }
                    CURSOR_ENABLED -> {
                        onLongPress()
                    }
                }
            },
            onLongPressEnd = {
                when (cursorMode) {
                    CURSOR_DISABLED -> {
                        onCapturedLongPressEnd()
                    }
                    CURSOR_ENABLED -> {
                        onLongPressEnd()
                    }
                }
            },
            onPointerMove = { offset, isMoveOnly ->
                when (cursorMode) {
                    CURSOR_DISABLED -> {
                        updateMousePointer(false)
                        onCapturedMove(offset)
                    }
                    CURSOR_ENABLED -> {
                        pointerPosition = if (isMoveOnly || controlMode == MouseControlMode.SLIDE) {
                            updateMousePointer(true)
                            Offset(
                                x = (pointerPosition.x + offset.x * speedFactor).coerceIn(0f, screenWidth),
                                y = (pointerPosition.y + offset.y * speedFactor).coerceIn(0f, screenHeight)
                            )
                        } else {
                            updateMousePointer(!hideMouseInClickMode)
                            //当前手指的绝对坐标
                            offset
                        }
                        updatePointerPos(pointerPosition)
                    }
                }
            },
            onMouseMove = { offset, relative ->
                if (gameGrabbing) {
                    // 抓取期间只转发相对位移，捕获完成前到达的绝对坐标不是视角增量
                    if (relative) onCapturedMove(offset)
                } else {
                    updateMousePointer(relative)
                    pointerPosition = if (relative) {
                        MouseMotionMapper.movePointer(pointerPosition, offset, speedFactor, screenSize)
                    } else offset
                    updatePointerPos(pointerPosition)
                }
            },
            onMouseScroll = onMouseScroll,
            onMouseButton = onMouseButton,
            isMoveOnlyPointer = isMoveOnlyPointer,
            onOccupiedPointer = onOccupiedPointer,
            onReleasePointer = onReleasePointer,
            enableScrollGesture = enableScrollGesture && cursorMode == CURSOR_ENABLED,
            onScrollGesture = onScrollGesture,
            requestFocusKey = cursorMode
        )
    }
}