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

import com.movtery.zalithlauncher.keepalive.TaskKeepAlive
import com.movtery.zalithlauncher.ui.AndroidStringText
import com.movtery.zalithlauncher.utils.network.isInterruptedIOException
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

object TaskSystem {
    private val scope = CoroutineScope(Dispatchers.Default)
    private val _tasksFlow: MutableStateFlow<List<Task>> = MutableStateFlow(emptyList())
    val tasksFlow = _tasksFlow.asStateFlow()

    /**
     * 应用级协程作用域：任务流需要跨越界面生命周期执行时，
     * 应使用该作用域，而不是界面级的 viewModelScope
     */
    val applicationScope: CoroutineScope get() = scope

    private val _taskFlowsFlow: MutableStateFlow<List<RegisteredTaskFlow>> = MutableStateFlow(emptyList())
    /**
     * 任务流注册表，登记当前正在执行的任务流
     */
    val taskFlowsFlow = _taskFlowsFlow.asStateFlow()

    /**
     * 注册任务流执行器。若当前已注册的任务流与新任务流互斥，则拒绝注册
     * @return 是否注册成功
     */
    @Synchronized
    fun registerFlow(executor: TaskFlowExecutor, registration: TaskFlowRegistration): Boolean {
        if (hasConflictingFlow(registration.type)) return false
        _taskFlowsFlow.update {
            it + RegisteredTaskFlow(
                id = executor.uuid,
                type = registration.type,
                title = registration.title,
                hideable = registration.hideable,
                logOutput = registration.logOutput,
                executor = executor,
                onCancel = registration.onCancel
            )
        }
        return true
    }

    /**
     * 注销任务流执行器
     */
    @Synchronized
    fun unregisterFlow(id: String) {
        _taskFlowsFlow.update { flows -> flows.filterNot { it.id == id } }
    }

    /**
     * 设置任务流的对话框是否被用户隐藏
     */
    fun setFlowHidden(id: String, hidden: Boolean) {
        _taskFlowsFlow.value.find { it.id == id }?.updateHidden(hidden)
    }

    /**
     * 当前所有任务流记录的目标安装信息集合
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val installTargetsFlow: Flow<Set<TaskFlowInfo.InstallTarget>> = taskFlowsFlow.flatMapLatest { flows ->
        val infoFlows = flows.map { it.info }
        if (infoFlows.isEmpty()) {
            flowOf(emptySet())
        } else {
            combine(infoFlows) { infos ->
                infos.mapNotNullTo(mutableSetOf()) { it as? TaskFlowInfo.InstallTarget }
            }
        }
    }

    /**
     * @return 当前所有任务流记录的目标安装信息集合
     */
    fun getInstallTargets(): Set<TaskFlowInfo.InstallTarget> =
        _taskFlowsFlow.value.mapNotNullTo(mutableSetOf()) { it.info.value as? TaskFlowInfo.InstallTarget }

    /**
     * 判断指定安装目录下、指定名称的版本文件夹，是否正是当前某个任务流正在安装的目标版本
     */
    fun isInstallingTarget(installDir: File, versionFolderName: String): Boolean =
        getInstallTargets().containsTarget(installDir, versionFolderName)

    private val _textInputRequest = MutableStateFlow<TextInputRequest?>(null)
    /**
     * 当前待处理的全局文本输入请求（同时至多处理一个）
     */
    val textInputRequest = _textInputRequest.asStateFlow()

    /**
     * 挂起等待用户在全局文本输入对话框中输入文本：
     * 用户确认后恢复输入的文本；用户取消或协程被取消时，
     * 请求被移除并抛出 [CancellationException]，任务流走正常取消通道结束
     */
    suspend fun awaitTextInput(
        title: AndroidStringText,
        initialValue: String = "",
        validator: (String) -> AndroidStringText? = { null }
    ): String = suspendCancellableCoroutine { cont ->
        val request = TextInputRequest(title, initialValue, validator, cont)
        // 防御性地取消上一个未被处理的请求，避免其协程永久挂起
        _textInputRequest.getAndUpdate { request }?.cancel()
        cont.invokeOnCancellation {
            clearTextInputRequest(request)
        }
    }

    /**
     * 移除指定的文本输入请求（仅当它仍是当前请求时）
     */
    internal fun clearTextInputRequest(request: TextInputRequest) {
        _textInputRequest.compareAndSet(request, null)
    }

    /**
     * 是否已注册与 [type] 互斥的任务流，依次覆盖三种情况：
     * 1. 任务与已注册的其他类型任务互斥（双方都在互斥池中）
     * 2. 任务与同类型的已注册任务互斥（[TaskFlowType.exclusiveWithSelf]）
     * 3. 找不到任何互斥任务，可以通行
     */
    fun hasConflictingFlow(type: TaskFlowType): Boolean {
        return _taskFlowsFlow.value.any { it.type.conflictsWith(type) }
    }

    private val allJobs = ConcurrentHashMap<String, Job>()
    private val allListeners = ConcurrentHashMap<String, () -> Unit>()

    /**
     * 提交并立即运行任务
     */
    fun submitTask(task: Task) {
        if (containsTask(task)) return
        addTask(task)
        //持有保活，避免启动器切至后台后任务被系统中断
        TaskKeepAlive.acquire()

        allJobs[task.id] = scope.launch(task.dispatcher) {
            try {
                task.updateStage(TaskStage.RUNNING)
                task.task(this@launch, task)
                task.updateStage(TaskStage.COMPLETED)
            } catch (th: Throwable) {
                if (th is CancellationException || th.isInterruptedIOException()) return@launch
                task.onError(th)
            } finally {
                task.onFinally()
            }
        }.also { job ->
            job.invokeOnCompletion {
                try {
                    onTaskEnded(task)
                } finally {
                    //确保保活一定被释放，避免任务异常导致前台服务无法停止
                    TaskKeepAlive.release()
                }
            }
        }
    }

    /**
     * 提交并立即运行任务
     * 若任务已存在，则忽略，但任务监听器会被覆盖
     * @param onEnded 任务结束时的监听器
     */
    fun submitTask(task: Task, onEnded: () -> Unit) {
        putTaskEndedListener(taskId = task.id, onEnded = onEnded)
        submitTask(task)
    }

    /**
     * 添加任务结束的监听器，监听器会在任务的一切流程结束时被调用
     * 任务监听器执行时发生的异常将会被忽略
     * @param taskId 指定监听器应用到的哪个任务上
     */
    fun putTaskEndedListener(taskId: String, onEnded: () -> Unit) {
        allListeners[taskId] = onEnded
    }

    /**
     * 移除任务流程结束的监听器
     */
    fun removeTaskEndedListener(taskId: String) =
        allListeners.remove(taskId)

    private fun onTaskEnded(task: Task) {
        removeTask(task)
        runCatching {
            allListeners[task.id]?.invoke()
        }
        allJobs.remove(task.id)
        removeTaskEndedListener(task.id)
    }

    private fun onTaskCanceled(task: Task) {
        scope.launch {
            task.onCancel()
        }
        onTaskEnded(task)
    }

    /**
     * 取消任务
     */
    fun cancelTask(task: Task) {
        allJobs[task.id]?.cancel()
        onTaskCanceled(task)
    }

    /**
     * 取消任务
     */
    fun cancelTask(id: String) {
        allJobs[id]?.cancel()
        _tasksFlow.value.find { it.id == id }?.let { onTaskCanceled(it) }
    }

    /**
     * @return 是否包括任务
     */
    fun containsTask(task: Task) = _tasksFlow.value.contains(task)

    /**
     * @return 是否包括任务
     */
    fun containsTask(id: String) = _tasksFlow.value.any { it.id == id }

    /**
     * 停止所有任务
     */
    fun stopAll() {
        scope.cancel()
        _tasksFlow.update { emptyList() }
        _taskFlowsFlow.update { emptyList() }
        _textInputRequest.getAndUpdate { null }?.cancel()
        allJobs.clear()
        allListeners.clear()
        TaskKeepAlive.reset()
    }

    private fun addTask(task: Task) {
        _tasksFlow.update { it + task }
    }

    private fun removeTask(task: Task) {
        _tasksFlow.update { it - task }
    }
}