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

import android.hardware.input.InputManager
import android.os.SystemClock
import android.view.InputDevice
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import com.movtery.zalithlauncher.setting.enums.MouseControlMode
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 当前窗口的鼠标状态
 * @property connected 是否接有鼠标或触控板
 * @property captured 指针是否已被系统捕获
 */
internal data class MouseUiState(val connected: Boolean = false, val captured: Boolean = false) {
    /**
     * 是否显示虚拟鼠标指针
     * @param usingMouse 当前是否在使用实体鼠标
     * @param mode 触摸控制模式
     * @param hideOnClick 点击控制模式下是否隐藏指针
     */
    fun showVirtualPointer(usingMouse: Boolean, mode: MouseControlMode, hideOnClick: Boolean): Boolean =
        when {
            connected && usingMouse -> captured
            mode == MouseControlMode.CLICK -> !hideOnClick
            else -> mode == MouseControlMode.SLIDE
        }
}

/** 向同一窗口内的布局提供共用的捕获控制器 */
internal val LocalMouseCapture = staticCompositionLocalOf<MouseCaptureController?> { null }

/** 取当前窗口的捕获控制器，没有则绑定当前 View 新建一个 */
@Composable
internal fun rememberMouseCapture(): MouseCaptureController {
    val view = LocalView.current
    return LocalMouseCapture.current ?: remember(view) { MouseCaptureController(view) }
}

/**
 * 为单个窗口管理指针捕获
 * 捕获是异步的，系统确认之前事件仍按绝对坐标到达，捕获也可能被系统随时收回；
 * 请求带超时与有限次的重试，重试耗尽后不再自动发起
 * 同时跟踪鼠标、触控板的连接情况
 * @param view 发起捕获的视图
 * @param uptimeMillis 计时用的时钟
 */
internal class MouseCaptureController(
    private val view: View,
    private val uptimeMillis: () -> Long = SystemClock::uptimeMillis
) :
    InputManager.InputDeviceListener, ViewTreeObserver.OnWindowFocusChangeListener {
    private val manager = view.context.getSystemService(InputManager::class.java)
    private val devices = mutableSetOf<Int>()
    private val _state = MutableStateFlow(MouseUiState())
    val state = _state.asStateFlow()

    private var adapter: AndroidMouseInputAdapter? = null
    // 挂接的是否为游戏画面的输入，是则受 gameEnabled 约束
    private var gameInput = false
    private var gameEnabled = true
    private var resumed = false
    private var wantsCapture = false
    // 已发出请求，系统尚未回应
    private var requestPending = false
    // 已主动释放实际捕获，系统尚未确认
    private var selfReleasePending = false
    // 本轮已发出的请求数，含首次
    private var attempts = 0
    private var loggedExhaustion = false
    private var retryScheduled = false
    // 本次获得捕获的时刻
    private var capturedAt = 0L

    private val retryCapture = Runnable {
        retryScheduled = false
        syncCapture()
    }
    private val captureTimeout = Runnable {
        // 超时仍没有回应：先核实实际状态，确实没捕获再按失败重试
        if (requestPending) {
            if (view.hasPointerCapture()) {
                onCaptureChanged(true)
            } else {
                requestPending = false
                scheduleRetry()
            }
        }
    }

    /** 捕获与输入当前是否生效：界面在前台、窗口有焦点，且游戏输入未被禁用 */
    val enabled: Boolean
        get() = resumed && view.hasWindowFocus() && (!gameInput || gameEnabled)

    /** 供窗口分发事件用的游戏输入适配器；挂接的不是游戏输入或未生效时为 null */
    val activeGameInput: AndroidMouseInputAdapter?
        get() = adapter?.takeIf { gameInput && enabled }

    /**
     * @param input 挂接的输入适配器
     * @param game 是否为游戏画面的输入，是则受 [setGameEnabled] 控制
     */
    fun attach(input: AndroidMouseInputAdapter, game: Boolean) {
        adapter = input
        gameInput = game
        manager?.registerInputDeviceListener(this, null)
        manager?.inputDeviceIds?.forEach { updateDevice(it) }
        view.viewTreeObserver.addOnWindowFocusChangeListener(this)
        updateCapture(view.hasPointerCapture())
    }

    fun detach() {
        setResumed(false)
        wantsCapture = false
        selfReleasePending = false
        manager?.unregisterInputDeviceListener(this)
        view.viewTreeObserver.removeOnWindowFocusChangeListener(this)
        adapter = null
        devices.clear()
        _state.value = MouseUiState()
    }

    fun setResumed(value: Boolean) {
        resumed = value
        syncCapture()
    }

    fun setGameEnabled(value: Boolean) {
        if (gameEnabled == value) return
        gameEnabled = value
        syncCapture()
    }

    fun setCaptureRequested(request: Boolean) {
        if (wantsCapture != request) {
            // 正常切换坐标分发方式时保留按键，让跨游戏 GUI 的长按继续
            wantsCapture = request
            if (!request) releaseCapture()
        }
        syncCapture()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus) {
            syncCapture()
        } else {
            adapter?.reset()
            releaseCapture()
        }
    }

    fun onCaptureChanged(captured: Boolean) {
        if (adapter == null) return
        val lostCapture = !captured && _state.value.captured
        val expectedRelease = !captured && selfReleasePending
        val failedRequest = !captured && requestPending && !expectedRelease
        // 捕获稳定过一阵再丢失，说明系统允许捕获，重置重试额度；
        // 刚拿到就被收回则不重置，避免无限请求
        if (lostCapture && uptimeMillis() - capturedAt >= STABLE_CAPTURE_MILLIS) {
            attempts = 0
            loggedExhaustion = false
        }
        // 主动释放的确认不属于当前重新请求，不能清掉新请求的等待状态
        if (!expectedRelease) {
            requestPending = false
            view.removeCallbacks(captureTimeout)
        }
        if (captured) {
            selfReleasePending = false
            view.removeCallbacks(retryCapture)
            retryScheduled = false
        }
        val transition = updateCapture(captured)
        if (expectedRelease) selfReleasePending = false
        if (captured && (!enabled || !wantsCapture)) {
            releaseCapture()
        } else if (transition.recaptureImmediately) {
            // 主动释放的确认晚于重新请求，跳过重试退避
            syncCapture()
        } else if ((lostCapture || failedRequest) && enabled && wantsCapture) {
            scheduleRetry()
        }
    }

    private fun syncCapture() {
        if (adapter == null) return
        val captured = view.hasPointerCapture()
        updateCapture(captured)
        if (!enabled) adapter?.reset()
        if (!enabled || !wantsCapture) {
            releaseCapture()
        } else if (!captured && !requestPending && !retryScheduled && attempts < MAX_CAPTURE_ATTEMPTS) {
            attempts++
            requestPending = true
            // 系统可能对请求不作回应，超时后由 captureTimeout 收尾
            view.postDelayed(captureTimeout, CAPTURE_TIMEOUT_MILLIS)
            view.requestPointerCapture()
        }
    }

    private fun scheduleRetry() {
        if (adapter == null || !enabled || !wantsCapture || retryScheduled) return
        if (attempts >= MAX_CAPTURE_ATTEMPTS) {
            // 重试额度已用完，记一条日志后放弃
            if (!loggedExhaustion) {
                loggedExhaustion = true
                Logger.warning(TAG, "Pointer capture failed $MAX_CAPTURE_ATTEMPTS times, retries suspended")
            }
            return
        }
        // 每次重试的等待时间翻倍
        retryScheduled = true
        view.postDelayed(retryCapture, RETRY_DELAY_MILLIS shl (attempts - 1).coerceAtLeast(0))
    }

    private fun releaseCapture() {
        // 请求还没得到回应时也释放一次，免得稍后被授予
        val captured = view.hasPointerCapture()
        val release = captured || requestPending
        requestPending = false
        retryScheduled = false
        attempts = 0
        loggedExhaustion = false
        view.removeCallbacks(captureTimeout)
        view.removeCallbacks(retryCapture)
        if (release) {
            if (captured) selfReleasePending = true
            view.releasePointerCapture()
        }
    }

    private fun updateCapture(captured: Boolean): MouseCaptureTransition {
        val transition = resolveMouseCaptureTransition(
            captured = captured,
            captureRequested = wantsCapture,
            enabled = enabled,
            selfReleasePending = selfReleasePending
        )
        if (captured) requestPending = false
        if (_state.value.captured == captured) return transition
        // 主动释放的确认即使晚于重新请求，也不能当成意外丢失清掉按键
        if (captured) capturedAt = uptimeMillis() else if (transition.resetButtons) adapter?.reset()
        _state.value = _state.value.copy(captured = captured)
        return transition
    }

    private fun updateDevice(id: Int) {
        val device = manager?.getInputDevice(id)
        if (device != null && (device.sources.isMouseSource() || device.supportsSource(InputDevice.SOURCE_TOUCHPAD))) {
            devices.add(id)
        } else {
            devices.remove(id)
            adapter?.removeDevice(id)
        }
        _state.value = _state.value.copy(connected = devices.isNotEmpty())
    }

    override fun onInputDeviceAdded(deviceId: Int) {
        updateDevice(deviceId)
        syncCapture()
    }

    override fun onInputDeviceChanged(deviceId: Int) {
        updateDevice(deviceId)
        syncCapture()
    }

    override fun onInputDeviceRemoved(deviceId: Int) {
        devices.remove(deviceId)
        adapter?.removeDevice(deviceId)
        _state.value = _state.value.copy(connected = devices.isNotEmpty())
    }

    private companion object {
        private const val TAG = "MouseCaptureController"
        /** 一轮内的请求次数上限，含首次请求 */
        const val MAX_CAPTURE_ATTEMPTS = 4
        /** 重试退避的基数，逐次翻倍 */
        const val RETRY_DELAY_MILLIS = 100L
        /** 等待系统回应捕获请求的时限 */
        const val CAPTURE_TIMEOUT_MILLIS = 1_000L
        /** 捕获持续达到该时长后才算稳定 */
        const val STABLE_CAPTURE_MILLIS = 2_000L
    }
}
