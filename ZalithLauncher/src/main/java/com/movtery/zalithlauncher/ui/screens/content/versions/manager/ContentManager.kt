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

package com.movtery.zalithlauncher.ui.screens.content.versions.manager

import android.content.Context
import com.movtery.zalithlauncher.game.version.ManagedContent
import com.movtery.zalithlauncher.setting.unit.AbstractSettingUnit
import com.movtery.zalithlauncher.ui.screens.content.elements.SortByEnum
import com.movtery.zalithlauncher.ui.screens.content.versions.elements.LoadingState
import com.movtery.zalithlauncher.utils.file.FolderFileCounter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.apache.commons.io.FileUtils
import java.io.File

private data class QueryFilter(
    val text: String = "",
    val context: Context? = null
)

private data class FilterParams<T>(
    val query: QueryFilter,
    val extraFilter: (T) -> Boolean,
    val sortBy: SortByEnum,
    val ascending: Boolean
)

/**
 * 通用内容管理器，统一管理版本下某类内容扫描、过滤、排序、选择与删除
 */
class ContentManager<T : ManagedContent>(
    private val scope: CoroutineScope,
    private val contentDir: File,
    /** 从目录全量读取内容 */
    private val readAll: suspend () -> List<T>,
    /** 支持的排序方式 */
    val supportedSortBy: List<SortByEnum>,
    /** 排序键：排序前一次性快照，保证排序过程中的比较结果稳定 */
    private val sortKeyProvider: (T, SortByEnum) -> List<Comparable<*>>,
    private val sortByUnit: AbstractSettingUnit<SortByEnum>,
    private val ascendingUnit: AbstractSettingUnit<Boolean>,
) {
    /** 目录文件计数，用于检测目录变化 */
    private val counter = FolderFileCounter(contentDir)

    private val _allItems = MutableStateFlow<List<T>>(emptyList())
    val allItems: StateFlow<List<T>> = _allItems.asStateFlow()

    private val _loadingState = MutableStateFlow<LoadingState>(LoadingState.None)
    val loadingState: StateFlow<LoadingState> = _loadingState.asStateFlow()

    private val _selected = MutableStateFlow<Set<T>>(emptySet())
    val selected: StateFlow<Set<T>> = _selected.asStateFlow()

    private val queryFlow = MutableStateFlow(QueryFilter())

    /** 当前的名称搜索词 */
    val nameQuery: StateFlow<String> = queryFlow
        .map { it.text }
        .distinctUntilChanged()
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = ""
        )

    /** 类型特有的额外过滤条件 */
    private val extraFilterFlow = MutableStateFlow<(T) -> Boolean>({ true })

    /** 内容被原地修改的标记，驱动依赖这些状态的派生计算 */
    private val _mutationTick = MutableStateFlow(0L)
    val mutationTick: StateFlow<Long> = _mutationTick.asStateFlow()

    private val filterParams = combine(
        queryFlow,
        extraFilterFlow,
        sortByUnit.flow,
        ascendingUnit.flow,
        _mutationTick
    ) { query, extraFilter, sortBy, ascending, _ ->
        FilterParams(query, extraFilter, sortBy, ascending)
    }

    /** 过滤排序后的内容，为 null 表示目录本身没有内容 */
    val filteredItems: StateFlow<List<T>?> = combine(_allItems, filterParams) { items, params ->
        items.takeIf { it.isNotEmpty() }?.let { list ->
            val filtered = list.filter { item ->
                params.extraFilter(item) &&
                        (params.query.text.isEmpty() || item.matchesQuery(params.query.text, params.query.context))
            }
            sortWithSnapshot(filtered, params.sortBy, params.ascending)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = scope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    private var refreshJob: Job? = null

    init {
        refresh(checkCount = false)
    }

    /**
     * 全量刷新
     */
    fun refresh(checkCount: Boolean = true) {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val currentJob = coroutineContext[Job]
            _loadingState.value = LoadingState.Loading
            _selected.value = emptySet()
            if (checkCount) counter.checkDir()

            try {
                _allItems.value = readAll()
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (refreshJob === currentJob) {
                    // 只有最后一次刷新有权复位状态
                    _loadingState.value = LoadingState.None
                    refreshJob = null
                }
            }
        }
    }

    /**
     * 检查目录内文件数量，若与上次记录不同则刷新
     */
    fun checkCountAndRefresh() {
        val isUnchecked = counter.isUnchecked()
        if (counter.checkDir() && !isUnchecked && refreshJob == null) {
            refresh(checkCount = false)
        }
    }

    /**
     * 删除指定内容
     * @return 是否成功删除
     */
    suspend fun delete(item: T): Boolean = withContext(Dispatchers.IO) {
        if (!FileUtils.deleteQuietly(item.file)) return@withContext false
        // 删除文件后仅从列表中移除该项，不触发全量刷新
        _allItems.update { list -> list - item }
        _selected.update { it - item }
        counter.checkDir()
        true
    }

    /**
     * 文件已被外部删除后，按文件从状态中同步移除
     */
    fun removeAllByFile(files: Collection<File>) {
        if (files.isEmpty()) return
        val paths = files.mapTo(HashSet()) { it.absolutePath }
        _allItems.update { list -> list.filterNot { item -> item.file.absolutePath in paths } }
        _selected.update { sel -> sel.filterNotTo(mutableSetOf()) { it.file.absolutePath in paths } }
        counter.checkDir()
    }

    /**
     * 用新内容替换列表中的旧内容，选择状态随内容迁移
     */
    fun replaceItem(old: T, new: T) {
        if (old !in _allItems.value) return
        _allItems.update { list -> list.map { if (it == old) new else it } }
        _selected.update { sel -> if (old in sel) sel - old + new else sel }
    }

    fun updateQuery(text: String, context: Context? = null) {
        queryFlow.value = QueryFilter(text, context)
    }

    fun setExtraFilter(filter: (T) -> Boolean) {
        extraFilterFlow.value = filter
    }

    fun updateSortBy(sortBy: SortByEnum) {
        sortByUnit.save(sortBy)
    }

    fun toggleSortOrder() {
        ascendingUnit.save(!ascendingUnit.flow.value)
    }

    fun toggleSelected(item: T) {
        _selected.update { if (item in it) it - item else it + item }
    }

    /**
     * 全选当前过滤结果
     */
    fun selectAll() {
        _selected.update { sel -> sel + (filteredItems.value ?: emptyList()) }
    }

    fun clearSelection() {
        _selected.value = emptySet()
    }

    /**
     * 内容被外部原地修改后调用，驱动相关派生计算
     */
    fun notifyMutation() {
        _mutationTick.update { it + 1 }
    }

    private fun sortWithSnapshot(list: List<T>, sortBy: SortByEnum, ascending: Boolean): List<T> {
        val entries = list.map { it to sortKeyProvider(it, sortBy) }
        val comparator = Comparator<Pair<T, List<Comparable<*>>>> { (_, k1), (_, k2) ->
            compareKeys(k1, k2)
        }
        // 通过 reversed() 翻转顺序，而非对比较结果取反（取反无法翻转 Int.MIN_VALUE 的符号）
        return entries.sortedWith(if (ascending) comparator else comparator.reversed()).map { (item, _) -> item }
    }

    @Suppress("UNCHECKED_CAST")
    private fun compareKeys(k1: List<Comparable<*>>, k2: List<Comparable<*>>): Int {
        for (i in k1.indices) {
            val result = (k1[i] as Comparable<Any?>).compareTo(k2[i])
            if (result != 0) return result
        }
        return 0
    }
}
