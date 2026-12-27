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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 任务流注册信息：由 [TaskFlowExecutor] 在执行开始时注册到 [TaskSystem]，
 * 并在执行结束时（无论成功、失败还是被取消）自动注销
 * @param type 任务流类型，用于身份标识与互斥判断
 * @param title 任务流标题，展示在任务菜单与任务流对话框中
 * @param hideable 是否允许用户隐藏该任务流的对话框
 * @param logOutput 安装 JVM 实时日志输出的容器（可选）
 * @param onCancel 对话框取消按钮的动作；为空时默认取消任务流执行器
 */
data class TaskFlowRegistration(
    val type: TaskFlowType,
    val title: AndroidStringText,
    val hideable: Boolean = true,
    val logOutput: StateFlow<TaskLogOutput?>? = null,
    val onCancel: (() -> Unit)? = null
)

/**
 * 已注册到 [TaskSystem] 的任务流，不执行任务，仅登记任务流的身份与状态
 */
class RegisteredTaskFlow internal constructor(
    /** 任务流执行器的唯一识别码 */
    val id: String,
    /** 任务流类型 */
    val type: TaskFlowType,
    /** 任务流标题 */
    val title: AndroidStringText,
    /** 是否允许用户隐藏该任务流的对话框 */
    val hideable: Boolean,
    /** 安装 JVM 实时日志输出的容器（可选） */
    val logOutput: StateFlow<TaskLogOutput?>?,
    executor: TaskFlowExecutor,
    onCancel: (() -> Unit)?,
) {
    /** 任务流当前阶段的任务列表 */
    val tasksFlow: StateFlow<List<TitledTask>> = executor.tasksFlow

    /**
     * 任务流在执行过程中记录的附加信息
     */
    val info: StateFlow<TaskFlowInfo?> = executor.info

    /** 取消任务流 */
    val onCancel: () -> Unit = onCancel ?: {
        executor.cancel()
    }

    private val _hidden = MutableStateFlow(false)
    /** 用户是否隐藏了该任务流的对话框 */
    val hidden: StateFlow<Boolean> = _hidden.asStateFlow()

    /** 更新对话框的隐藏状态，仅供 [TaskSystem] 使用 */
    internal fun updateHidden(hidden: Boolean) {
        _hidden.value = hidden
    }
}