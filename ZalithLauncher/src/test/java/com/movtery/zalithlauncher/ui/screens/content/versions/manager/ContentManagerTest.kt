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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

private const val TIMEOUT = 10_000L

/** 测试用内容：基于真实文件，enabled 可变以模拟模组启用/禁用这类原地变更 */
private class TestContent(
    override val file: File,
    var enabled: Boolean = true
) : ManagedContent {
    override val key: String get() = file.absolutePath
    override fun matchesQuery(query: String, context: Context?): Boolean =
        file.name.contains(query, ignoreCase = true)
}

/** 内存版设置单元：避免单测环境依赖 MMKV */
private class MemorySettingUnit<V>(initial: V) : AbstractSettingUnit<V>("test", initial) {
    override fun readValue(): V = defaultValue
    override fun saveValue(v: V): V = v
}

/** 受控读取器：可对指定序号的读取挂起闸门，便于精确观察加载中间状态 */
private class GatedReads(private val read: () -> List<TestContent>) {
    private val gates = HashMap<Int, CompletableDeferred<Unit>>()
    var calls = 0
        private set

    fun gate(callIndex: Int): CompletableDeferred<Unit> =
        gates.getOrPut(callIndex) { CompletableDeferred() }

    suspend fun run(): List<TestContent> {
        val index = calls++
        gates[index]?.await()
        return read()
    }
}

class ContentManagerTest {
    private lateinit var dir: File
    private lateinit var scope: CoroutineScope
    private lateinit var reads: GatedReads
    private lateinit var sortByUnit: MemorySettingUnit<SortByEnum>
    private lateinit var ascendingUnit: MemorySettingUnit<Boolean>

    @Before
    fun setup() {
        dir = Files.createTempDirectory("content-manager-test").toFile()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        reads = GatedReads { readDir() }
        sortByUnit = MemorySettingUnit(SortByEnum.FileName)
        ascendingUnit = MemorySettingUnit(true)
    }

    @After
    fun tearDown() {
        scope.cancel()
        dir.deleteRecursively()
    }

    private fun readDir(): List<TestContent> =
        dir.listFiles()?.filter { it.isFile }?.map { TestContent(it) } ?: emptyList()

    private fun createManager(): ContentManager<TestContent> = ContentManager(
        scope = scope,
        contentDir = dir,
        readAll = { reads.run() },
        supportedSortBy = listOf(SortByEnum.FileName, SortByEnum.FileModifiedTime),
        sortKeyProvider = { item, sortBy ->
            when (sortBy) {
                SortByEnum.FileName -> listOf(item.file.name.lowercase(), item.file.name)
                SortByEnum.FileModifiedTime -> listOf(-item.file.lastModified())
                else -> error("This sorting method is not supported: $sortBy")
            }
        },
        sortByUnit = sortByUnit,
        ascendingUnit = ascendingUnit
    )

    private fun newFile(name: String, lastModified: Long? = null): File {
        val file = File(dir, name)
        file.writeText(name)
        lastModified?.let { file.setLastModified(it) }
        return file
    }

    private suspend fun ContentManager<TestContent>.awaitLoading() {
        withTimeout(TIMEOUT) {
            loadingState.first { it == LoadingState.Loading }
        }
    }

    private suspend fun ContentManager<TestContent>.awaitNone() {
        withTimeout(TIMEOUT) {
            loadingState.first { it == LoadingState.None }
        }
    }

    /** 等待初始刷新完成，且派生流完成一轮计算 */
    private suspend fun ContentManager<TestContent>.awaitLoaded(count: Int) {
        withTimeout(TIMEOUT) {
            allItems.first { it.size == count }
        }
        awaitNone()
        withTimeout(TIMEOUT) {
            filteredItems.first { it != null }
        }
    }

    private suspend fun ContentManager<TestContent>.awaitFilteredNames(expected: List<String>) {
        withTimeout(TIMEOUT) {
            filteredItems.first { it?.map { c -> c.file.name } == expected }
        }
    }

    private fun ContentManager<TestContent>.filteredNames(): List<String>? =
        filteredItems.value?.map { it.file.name }

    @Test
    fun initialLoadPopulatesItemsSortedByName() = runBlocking {
        newFile("Charlie.jar")
        newFile("alpha.jar")
        newFile("Beta.jar")
        val manager = createManager()
        manager.awaitLoaded(3)

        assertEquals(3, manager.allItems.value.size)
        //按文件名忽略大小写升序
        assertEquals(listOf("alpha.jar", "Beta.jar", "Charlie.jar"), manager.filteredNames())
    }

    @Test
    fun emptyDirKeepsFilteredNull() = runBlocking {
        reads.gate(0) //挂起初始读取，确保能观察到 Loading
        val manager = createManager()
        manager.awaitLoading()
        reads.gate(0).complete(Unit)
        manager.awaitNone()

        assertTrue(manager.allItems.value.isEmpty())
        //目录本身没有内容时为 null，而非空列表
        assertNull(manager.filteredItems.value)
        //空目录下全选是无操作
        manager.selectAll()
        assertTrue(manager.selected.value.isEmpty())
    }

    @Test
    fun queryFiltersByNameIgnoreCase() = runBlocking {
        newFile("Alpha.jar")
        newFile("beta.jar")
        newFile("Gamma.jar")
        val manager = createManager()
        manager.awaitLoaded(3)

        manager.updateQuery("ALPHA")
        manager.awaitFilteredNames(listOf("Alpha.jar"))
        assertEquals("ALPHA", manager.nameQuery.value)

        manager.updateQuery("")
        manager.awaitFilteredNames(listOf("Alpha.jar", "beta.jar", "Gamma.jar"))
    }

    @Test
    fun queryWithoutMatchReturnsEmptyListNotNull() = runBlocking {
        newFile("a.jar")
        val manager = createManager()
        manager.awaitLoaded(1)

        manager.updateQuery("no-such-mod")
        //过滤无结果是空列表，与“目录为空”(null) 区分开
        withTimeout(TIMEOUT) {
            manager.filteredItems.first { it != null && it.isEmpty() }
        }
        assertEquals(emptyList<String>(), manager.filteredNames())
    }

    @Test
    fun extraFilterCombinesWithQuery() = runBlocking {
        newFile("alpha.jar")
        newFile("beta.jar")
        val manager = createManager()
        manager.awaitLoaded(2)

        manager.setExtraFilter { it.file.name.startsWith("a") }
        manager.awaitFilteredNames(listOf("alpha.jar"))

        //查询词在额外过滤的结果集上继续过滤
        manager.updateQuery("eta")
        withTimeout(TIMEOUT) {
            manager.filteredItems.first { it != null && it.isEmpty() }
        }

        //替换额外过滤条件后，查询词继续生效
        manager.setExtraFilter { it.file.name.startsWith("b") }
        manager.awaitFilteredNames(listOf("beta.jar"))
    }

    @Test
    fun sortByModifiedTimeNewestFirstWhenAscending() = runBlocking {
        val now = System.currentTimeMillis()
        newFile("old.jar", now - 100_000)
        newFile("new.jar", now)
        val manager = createManager()
        manager.awaitLoaded(2)

        manager.updateSortBy(SortByEnum.FileModifiedTime)
        assertEquals(SortByEnum.FileModifiedTime, sortByUnit.flow.value)
        manager.awaitFilteredNames(listOf("new.jar", "old.jar"))

        manager.toggleSortOrder()
        assertFalse(ascendingUnit.flow.value)
        manager.awaitFilteredNames(listOf("old.jar", "new.jar"))
    }

    @Test
    fun toggleSortOrderReversesNameOrder() = runBlocking {
        newFile("a.jar")
        newFile("b.jar")
        val manager = createManager()
        manager.awaitLoaded(2)
        manager.awaitFilteredNames(listOf("a.jar", "b.jar"))

        manager.toggleSortOrder()
        manager.awaitFilteredNames(listOf("b.jar", "a.jar"))
    }

    @Test
    fun deleteRemovesItemLocallyWithoutTouchingLoadingState() = runBlocking {
        val a = newFile("a.jar")
        newFile("b.jar")
        newFile("c.jar")
        val manager = createManager()
        manager.awaitLoaded(3)

        val target = manager.allItems.value.first { it.file == a }
        manager.toggleSelected(target)

        assertTrue(manager.delete(target))

        //文件被删除，列表局部移除，加载状态全程保持 None
        assertFalse(a.exists())
        assertEquals(setOf("b.jar", "c.jar"), manager.allItems.value.map { it.file.name }.toSet())
        assertEquals(listOf("b.jar", "c.jar"), manager.filteredNames())
        assertTrue(manager.selected.value.isEmpty())
        assertEquals(LoadingState.None, manager.loadingState.value)
    }

    @Test
    fun deleteMissingFileReturnsFalseAndKeepsItem() = runBlocking {
        val a = newFile("a.jar")
        val manager = createManager()
        manager.awaitLoaded(1)

        //文件被外部删除后，删除应失败且不影响列表
        assertTrue(a.delete())
        val target = manager.allItems.value.first()
        assertFalse(manager.delete(target))

        assertEquals(1, manager.allItems.value.size)
        assertEquals(listOf("a.jar"), manager.filteredNames())
        assertEquals(LoadingState.None, manager.loadingState.value)
    }

    @Test
    fun deleteLastItemMakesFilteredNull() = runBlocking {
        newFile("a.jar")
        val manager = createManager()
        manager.awaitLoaded(1)

        assertTrue(manager.delete(manager.allItems.value.first()))
        withTimeout(TIMEOUT) {
            manager.filteredItems.first { it == null }
        }
        assertTrue(manager.allItems.value.isEmpty())
    }

    @Test
    fun deleteUpdatesCounterSoNoSpuriousRefresh() = runBlocking {
        newFile("a.jar")
        newFile("b.jar")
        val manager = createManager()
        manager.awaitLoaded(2)

        //建立计数基线
        manager.checkCountAndRefresh()
        assertTrue(manager.delete(manager.allItems.value.first { it.file.name == "a.jar" }))
        withTimeout(TIMEOUT) {
            manager.filteredItems.first { it?.size == 1 }
        }

        //delete 已同步目录计数，checkCountAndRefresh 不会再触发全量刷新
        val baseline = manager.allItems.value
        manager.checkCountAndRefresh()
        assertSame(baseline, manager.allItems.value)
    }

    @Test
    fun removeAllByFilePurgesStateAndSelection() = runBlocking {
        val a = newFile("a.jar")
        val b = newFile("b.jar")
        newFile("c.jar")
        val manager = createManager()
        manager.awaitLoaded(3)
        manager.selectAll()
        assertEquals(3, manager.selected.value.size)

        //模拟外部已删除文件（共享的批量删除对话框自行删文件）
        assertTrue(a.delete())
        assertTrue(b.delete())
        manager.removeAllByFile(listOf(File(dir, "a.jar"), File(dir, "b.jar")))

        assertEquals(listOf("c.jar"), manager.filteredNames())
        assertEquals(setOf("c.jar"), manager.selected.value.map { it.file.name }.toSet())
    }

    @Test
    fun removeAllByFileWithEmptyInputDoesNothing() = runBlocking {
        newFile("a.jar")
        val manager = createManager()
        manager.awaitLoaded(1)

        val baseline = manager.allItems.value
        manager.removeAllByFile(emptyList())
        assertSame(baseline, manager.allItems.value)
    }

    @Test
    fun replaceItemReplacesAndMigratesSelection() = runBlocking {
        newFile("a.jar")
        newFile("b.jar")
        val manager = createManager()
        manager.awaitLoaded(2)

        val old = manager.allItems.value.first { it.file.name == "b.jar" }
        manager.toggleSelected(old)

        //模拟重命名：文件路径变化，用新内容替换旧内容
        val renamed = File(dir, "c.jar")
        assertTrue(old.file.renameTo(renamed))
        val new = TestContent(renamed)
        manager.replaceItem(old, new)

        //列表按新名称重新排序，选择状态迁移到新内容
        manager.awaitFilteredNames(listOf("a.jar", "c.jar"))
        assertEquals(setOf(new), manager.selected.value)
        assertEquals(LoadingState.None, manager.loadingState.value)
    }

    @Test
    fun replaceUnknownItemDoesNothing() = runBlocking {
        newFile("a.jar")
        val manager = createManager()
        manager.awaitLoaded(1)

        val baseline = manager.allItems.value
        manager.replaceItem(TestContent(File(dir, "ghost.jar")), TestContent(File(dir, "x.jar")))
        assertSame(baseline, manager.allItems.value)
    }

    @Test
    fun selectionToggleSelectAllAndClear() = runBlocking {
        newFile("a.jar")
        newFile("b.jar")
        val manager = createManager()
        manager.awaitLoaded(2)

        val a = manager.allItems.value[0]
        val b = manager.allItems.value[1]
        manager.toggleSelected(a)
        assertEquals(setOf(a), manager.selected.value)
        manager.toggleSelected(a)
        assertTrue(manager.selected.value.isEmpty())

        manager.toggleSelected(b)
        manager.selectAll()
        assertEquals(setOf(a, b), manager.selected.value)

        manager.clearSelection()
        assertTrue(manager.selected.value.isEmpty())
    }

    @Test
    fun selectAllOnlyAddsFilteredItems() = runBlocking {
        newFile("alpha.jar")
        newFile("beta.jar")
        val manager = createManager()
        manager.awaitLoaded(2)

        manager.updateQuery("alpha")
        manager.awaitFilteredNames(listOf("alpha.jar"))
        manager.selectAll()
        assertEquals(setOf("alpha.jar"), manager.selected.value.map { it.file.name }.toSet())
    }

    @Test
    fun refreshClearsSelection() = runBlocking {
        newFile("a.jar")
        val manager = createManager()
        manager.awaitLoaded(1)
        manager.selectAll()
        assertEquals(1, manager.selected.value.size)

        reads.gate(1) //挂起下一次读取，确保能观察到刷新中的状态
        manager.refresh()
        manager.awaitLoading()
        //刷新开始时就已清空选择
        assertTrue(manager.selected.value.isEmpty())

        reads.gate(1).complete(Unit)
        manager.awaitNone()
        assertTrue(manager.selected.value.isEmpty())
    }

    @Test
    fun refreshReloadsFromDisk() = runBlocking {
        newFile("a.jar")
        val manager = createManager()
        manager.awaitLoaded(1)

        newFile("b.jar")
        manager.refresh()
        manager.awaitLoaded(2)
        manager.awaitFilteredNames(listOf("a.jar", "b.jar"))
    }

    @Test
    fun cancelledRefreshDoesNotResetLoadingState() = runBlocking {
        newFile("a.jar")
        reads.gate(0)
        reads.gate(1)
        val manager = createManager()
        manager.awaitLoading()

        //第二次刷新会取消第一次；等待第一次的收尾跑完，它不应复位加载状态
        manager.refresh()
        delay(500)
        assertEquals(LoadingState.Loading, manager.loadingState.value)

        reads.gate(1).complete(Unit)
        manager.awaitNone()
        assertEquals(1, manager.allItems.value.size)
    }

    @Test
    fun checkCountAndRefreshDetectsExternalChanges() = runBlocking {
        newFile("a.jar")
        val manager = createManager()
        manager.awaitLoaded(1)

        //首次调用仅建立计数基线（初始刷新不更新计数）
        manager.checkCountAndRefresh()
        val baseline = manager.allItems.value

        //目录无变化时不刷新（列表实例不变）
        manager.checkCountAndRefresh()
        assertSame(baseline, manager.allItems.value)

        //外部新增文件后被检测到并触发刷新
        newFile("b.jar")
        manager.checkCountAndRefresh()
        withTimeout(TIMEOUT) {
            manager.allItems.first { it.size == 2 }
        }
        manager.awaitNone()
        assertNotSame(baseline, manager.allItems.value)
    }

    @Test
    fun notifyMutationRederivesFilteredItems() = runBlocking {
        newFile("a.jar")
        newFile("b.jar")
        val manager = createManager()
        manager.awaitLoaded(2)

        //按启用状态过滤，模拟模组启用/禁用这类原地变更
        val contents = manager.allItems.value
        contents.first { it.file.name == "b.jar" }.enabled = false

        manager.setExtraFilter { it.enabled }
        manager.awaitFilteredNames(listOf("a.jar"))

        //原地启用 b 并通知变更，派生流重新计算
        contents.first { it.file.name == "b.jar" }.enabled = true
        manager.notifyMutation()
        manager.awaitFilteredNames(listOf("a.jar", "b.jar"))
    }
}
