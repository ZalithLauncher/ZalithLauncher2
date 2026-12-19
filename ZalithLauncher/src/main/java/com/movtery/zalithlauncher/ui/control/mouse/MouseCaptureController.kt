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

internal data class MouseUiState(val connected: Boolean = false, val captured: Boolean = false) {
    fun showVirtualPointer(usingMouse: Boolean, mode: MouseControlMode, hideOnClick: Boolean): Boolean =
        when {
            connected && usingMouse -> captured
            mode == MouseControlMode.CLICK -> !hideOnClick
            else -> mode == MouseControlMode.SLIDE
        }
}

internal val LocalMouseCapture = staticCompositionLocalOf<MouseCaptureController?> { null }

@Composable
internal fun rememberMouseCapture(): MouseCaptureController {
    val view = LocalView.current
    return LocalMouseCapture.current ?: remember(view) { MouseCaptureController(view) }
}

/** 每个窗口管理自己的捕获请求。只有收到系统确认后才切换到相对坐标。 */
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
    private var gameInput = false
    private var gameEnabled = true
    private var resumed = false
    private var wantsCapture = false
    private var requestPending = false
    private var attempts = 0
    private var loggedExhaustion = false
    private var retryScheduled = false
    private var capturedAt = 0L

    private val retryCapture = Runnable {
        retryScheduled = false
        syncCapture()
    }
    private val captureTimeout = Runnable {
        if (requestPending) {
            if (view.hasPointerCapture()) {
                onCaptureChanged(true)
            } else {
                requestPending = false
                scheduleRetry()
            }
        }
    }

    val enabled: Boolean
        get() = resumed && view.hasWindowFocus() && (!gameInput || gameEnabled)

    val activeGameInput: AndroidMouseInputAdapter?
        get() = adapter?.takeIf { gameInput && enabled }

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
            releaseCapture()
            adapter?.reset()
            wantsCapture = request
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
        val failedRequest = !captured && requestPending
        // 持续捕获成功后才恢复重试额度，避免系统立即释放捕获造成无限循环。
        if (lostCapture && uptimeMillis() - capturedAt >= STABLE_CAPTURE_MILLIS) {
            attempts = 0
            loggedExhaustion = false
        }
        requestPending = false
        view.removeCallbacks(captureTimeout)
        if (captured) {
            view.removeCallbacks(retryCapture)
            retryScheduled = false
        }
        updateCapture(captured)
        if (captured && (!enabled || !wantsCapture)) {
            releaseCapture()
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
            // 系统也可能完全不回复请求。超时后按同一重试额度处理。
            view.postDelayed(captureTimeout, CAPTURE_TIMEOUT_MILLIS)
            view.requestPointerCapture()
        }
    }

    private fun scheduleRetry() {
        if (adapter == null || !enabled || !wantsCapture || retryScheduled) return
        if (attempts >= MAX_CAPTURE_ATTEMPTS) {
            // 额度耗尽即静默放弃，这里至少留一条日志，方便排查“捕获后视角不动”类反馈
            if (!loggedExhaustion) {
                loggedExhaustion = true
                Logger.warning(TAG, "Pointer capture failed $MAX_CAPTURE_ATTEMPTS times, retries suspended")
            }
            return
        }
        retryScheduled = true
        view.postDelayed(retryCapture, RETRY_DELAY_MILLIS shl (attempts - 1).coerceAtLeast(0))
    }

    private fun releaseCapture() {
        val release = view.hasPointerCapture() || requestPending
        requestPending = false
        retryScheduled = false
        attempts = 0
        loggedExhaustion = false
        view.removeCallbacks(captureTimeout)
        view.removeCallbacks(retryCapture)
        if (release) view.releasePointerCapture()
    }

    private fun updateCapture(captured: Boolean) {
        if (captured) requestPending = false
        if (_state.value.captured == captured) return
        if (captured) capturedAt = uptimeMillis() else adapter?.reset()
        _state.value = _state.value.copy(captured = captured)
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
        const val MAX_CAPTURE_ATTEMPTS = 4 // 初始请求与最多三次退避重试
        const val RETRY_DELAY_MILLIS = 100L
        const val CAPTURE_TIMEOUT_MILLIS = 1_000L
        const val STABLE_CAPTURE_MILLIS = 2_000L
    }
}
