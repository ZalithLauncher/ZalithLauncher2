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
package com.movtery.zalithlauncher.coroutine

import com.movtery.zalithlauncher.ui.AndroidStringText
import kotlinx.coroutines.CancellableContinuation
import kotlin.coroutines.resume

/**
 * 全局文本输入请求：任务流执行中途需要用户输入文本时，
 * 通过 [TaskSystem.awaitTextInput] 注册该请求并挂起等待，
 * 由全局对话框引导用户输入或取消。
 * 输入对话框独立于任务流对话框渲染：任务流对话框被用户隐藏时，
 * 输入对话框依然会显示，任务流保持挂起直到用户输入或取消
 */
class TextInputRequest internal constructor(
    /** 输入对话框标题 */
    val title: AndroidStringText,
    /** 输入框初始文本 */
    val initialValue: String,
    /** 输入校验：返回错误文本；返回 null 表示输入合法 */
    val validator: (String) -> AndroidStringText?,
    private val continuation: CancellableContinuation<String>
) {
    /**
     * 用户确认输入：结束请求，并向挂起的任务流恢复输入的文本
     */
    fun confirm(value: String) {
        TaskSystem.clearTextInputRequest(this)
        continuation.resume(value)
    }

    /**
     * 用户取消输入：以取消信号结束请求，任务流将通过正常取消通道结束
     */
    fun cancel() {
        TaskSystem.clearTextInputRequest(this)
        continuation.cancel()
    }
}