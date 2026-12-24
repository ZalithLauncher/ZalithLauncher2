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

package com.movtery.zalithlauncher.game.download.engine

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlowSourceMonitorTest {

    /** 手动时钟：observe 的时间源，测试里以毫秒步进 */
    private class FakeClock {
        var nanos = 0L
        fun advanceMillis(millis: Long) {
            nanos += millis * 1_000_000L
        }
        fun now(): Long = nanos
    }

    private fun monitor(
        totalSize: Long,
        clock: FakeClock,
        peak: () -> Long = { 0L },
        maxConnections: Int = 1
    ) = SlowSourceMonitor(
        totalSize = totalSize,
        bandwidthPeak = peak,
        maxConnections = maxConnections,
        nanoTime = clock::now
    )

    /** 先在 t=0 落一个样本，再按每秒速率序列逐秒推进，返回最后一次 observe 的结果 */
    private fun feedSeconds(
        monitor: SlowSourceMonitor,
        clock: FakeClock,
        totalSize: Long,
        ratePerSecond: List<Long>
    ): Boolean {
        var result = monitor.observe(0, totalSize)
        var written = 0L
        for (rate in ratePerSecond) {
            clock.advanceMillis(1_000)
            written += rate
            result = monitor.observe(written, totalSize - written)
        }
        return result
    }

    /** 以固定速率推进 [seconds] 秒 */
    private fun feedSeconds(
        monitor: SlowSourceMonitor,
        clock: FakeClock,
        totalSize: Long,
        rateBytesPerSec: Long,
        seconds: Int
    ): Boolean = feedSeconds(monitor, clock, totalSize, List(seconds) { rateBytesPerSec })

    // ---- 宽限期与窗口行为 ----

    @Test
    fun `warm-up window suppresses judgement`() {
        val clock = FakeClock()
        val total = 100 * MiB
        val monitor = monitor(total, clock, peak = { 100 * MiB })
        //极低速率推进 4 秒，窗口未满：不判定
        assertFalse(feedSeconds(monitor, clock, total, KiB, seconds = 4))
        //第 5 秒窗口就绪，同样的低速率立刻被判不划算
        clock.advanceMillis(1_000)
        assertTrue(monitor.observe(5 * KiB, total - 5 * KiB))
    }

    @Test
    fun `a connection that recovers inside the window is not judged`() {
        val clock = FakeClock()
        val total = 100 * MiB
        val monitor = monitor(total, clock, peak = { 10 * MiB })
        //4 秒 20KiB/s 滴漏后恢复到 2MiB/s：窗口均值约 425KiB/s，ETA 约 235s
        //主判据阈值 640s、时长墙 1000s，均不成立
        val rates = List(4) { 20 * KiB } + listOf(2 * MiB)
        assertFalse(feedSeconds(monitor, clock, total, rates))
    }

    @Test
    fun `a collapse inside the window is judged once old samples drain`() {
        val clock = FakeClock()
        val total = 100 * MiB
        val monitor = monitor(total, clock, peak = { 10 * MiB })
        var written = 0L
        fun step(rate: Long): Boolean {
            clock.advanceMillis(1_000)
            written += rate
            return monitor.observe(written, total - written)
        }
        monitor.observe(0, total)
        //6 秒 2MiB/s 全速：ETA 约 44s，健康
        repeat(6) { assertFalse(step(2 * MiB)) }
        //崩到 10KiB/s：前 4 秒窗口里仍混着全速样本，不判
        repeat(4) { assertFalse(step(10 * KiB)) }
        //第 5 秒旧样本排空，窗口只剩滴漏：判定成立
        assertTrue(step(10 * KiB))
    }

    // ---- 主判据（相对带宽峰值） ----

    @Test
    fun `main criterion fires when peak bandwidth dwarfs the connection`() {
        val clock = FakeClock()
        val total = 4 * MiB
        //峰值 100MiB/s：该文件全速只需 0.04s，K=64 阈值约 2.6s；50KiB/s 下 ETA 约 77s
        //（兜底墙为 90s 不会触发，此用例隔离验证主判据）
        val monitor = monitor(total, clock, peak = { 100 * MiB })
        assertTrue(feedSeconds(monitor, clock, total, 50 * KiB, seconds = 5))
    }

    @Test
    fun `connection near fair share stays clear`() {
        val clock = FakeClock()
        val total = 64 * MiB
        //2MiB/s 对 100MiB/s 峰值：速率比 50 < K=64，主判据与时长墙（655s）均不成立
        val monitor = monitor(total, clock, peak = { 100 * MiB })
        assertFalse(feedSeconds(monitor, clock, total, 2 * MiB, seconds = 6))
    }

    @Test
    fun `stale peak within twice the current throughput stays clear`() {
        val clock = FakeClock()
        val total = GiB
        //峰值停留在 1 分钟前的 16MiB/s，而当前实际总吞吐只有 8MiB/s（64 连接各 128KiB/s）
        //K=128 的 2 倍余量正好吸收 2 倍内的峰值滞后：ETA 8187s < 阈值 8192s
        val monitor = monitor(total, clock, peak = { 16 * MiB }, maxConnections = 64)
        assertFalse(feedSeconds(monitor, clock, total, 128 * KiB, seconds = 6))
    }

    @Test
    fun `fourfold stale peak can misfire until the windowed peak re-bases`() {
        val clock = FakeClock()
        val total = GiB
        //网络在窗口期内骤降 4 倍（峰值 32MiB/s，实际总吞吐 8MiB/s）且并发打满：
        //阈值被过时的峰值压到 4096s < ETA 8187s —— 会误判。
        //这是均衡档已接受的取舍：窗口峰值最多 60s 自我修正，期间每个受影响文件浪费一次重连。
        val monitor = monitor(total, clock, peak = { 32 * MiB }, maxConnections = 64)
        assertTrue(feedSeconds(monitor, clock, total, 128 * KiB, seconds = 5))
    }

    @Test
    fun `k factor scales with the connection cap`() {
        val clock = FakeClock()
        val total = 2 * GiB
        //并发上限 256 → K=512，阈值 32768s：满并发公平份额（128KiB/s，ETA 16379s）不触发。
        //若 K 固定 64（阈值 4096s）此处必然误判。
        val monitor = monitor(total, clock, peak = { 32 * MiB }, maxConnections = 256)
        assertFalse(feedSeconds(monitor, clock, total, 128 * KiB, seconds = 5))
    }

    // ---- 兜底时长墙（峰值不可信时） ----

    @Test
    fun `unknown peak falls back to the absolute time wall`() {
        val total = 2 * MiB // 时长墙取下限 90s；剩余字节全程保持在 1MB 判定门槛之上
        //32KiB/s → ETA 约 59s < 90s：峰值未知也不冤枉慢速但够用的连接
        val clockA = FakeClock()
        assertFalse(feedSeconds(monitor(total, clockA, peak = { 0L }), clockA, total, 32 * KiB, seconds = 5))
        //5KiB/s → ETA 约 404s > 90s：触墙
        val clockB = FakeClock()
        assertTrue(feedSeconds(monitor(total, clockB, peak = { 0L }), clockB, total, 5 * KiB, seconds = 5))
    }

    @Test
    fun `zero movement inside the window counts as infinite eta`() {
        val clock = FakeClock()
        val total = 4 * MiB // 时长墙 90s
        val monitor = monitor(total, clock)
        assertTrue(feedSeconds(monitor, clock, total, 0, seconds = 5))
    }

    // ---- 超大文件回归：网络良好、合法耗时几十分钟不得误判 ----

    @Test
    fun `huge file at a fair share on a healthy network is not judged`() {
        val clock = FakeClock()
        val total = 2 * GiB
        //50MiB/s 带宽、64 并发，公平份额 800KiB/s：ETA 约 44 分钟，属合法长耗时。
        //主判据阈值 5243s、时长墙 20972s（不封顶），均不成立
        val monitor = monitor(total, clock, peak = { 50 * MiB }, maxConnections = 64)
        assertFalse(feedSeconds(monitor, clock, total, 800 * KiB, seconds = 6))
    }

    @Test
    fun `huge file at drip rate is still caught`() {
        val clock = FakeClock()
        val total = 2 * GiB
        //50KiB/s 滴漏：ETA 约 11.6 小时 > 时长墙 20972s。
        //超大文件的墙等价于"持续低于 100KiB/s 即不划算"的速率底线
        val monitor = monitor(total, clock, peak = { 50 * MiB }, maxConnections = 64)
        assertTrue(feedSeconds(monitor, clock, total, 50 * KiB, seconds = 5))
    }

    @Test
    fun `huge file far below fair share is caught by the main criterion alone`() {
        val clock = FakeClock()
        val total = 2 * GiB
        //300KiB/s 高于墙的速率底线（墙 ETA 上限 20972s > ETA 6990s），
        //但相对公平份额 800KiB/s 明显被限速：主判据阈值 5243s < ETA 6990s，触发
        val monitor = monitor(total, clock, peak = { 50 * MiB }, maxConnections = 64)
        assertTrue(feedSeconds(monitor, clock, total, 300 * KiB, seconds = 5))
    }

    @Test
    fun `fair share at full concurrency stays clear under the k factor margin`() {
        val clock = FakeClock()
        val total = GiB
        //总吞吐 8MiB/s、64 并发打满，每连接 128KiB/s 公平份额：ETA 约 2.3 小时。
        //主判据阈值 16384s、时长墙 10486s，均不成立——管道已饱和，换源无意义
        val monitor = monitor(total, clock, peak = { 8 * MiB }, maxConnections = 64)
        assertFalse(feedSeconds(monitor, clock, total, 128 * KiB, seconds = 6))
    }

    // ---- 武装与判定门槛 ----

    @Test
    fun `remaining below one MiB stops judgement`() {
        val clock = FakeClock()
        val monitor = monitor(2 * MiB, clock, peak = { 100 * MiB })
        monitor.observe(0, 2 * MiB)
        repeat(5) { clock.advanceMillis(1_000) }
        //窗口已满、速率极低，但剩余不足 1MB：不判定
        assertFalse(monitor.observe(100 * KiB, 512 * KiB))
    }

    @Test
    fun `arm requires a guard, abort permission and a knowable remaining size`() {
        val guard = SpeedGuard(expectedSize = 1024, bandwidthPeak = { 0L }, maxConnections = 1)
        assertNull(SlowSourceMonitor.arm(null, true, ContentEncoding.IDENTITY, 1024, 0))
        //不允许慢速中止的尝试（如最后一源重连额度用尽）不武装
        assertNull(SlowSourceMonitor.arm(guard, false, ContentEncoding.IDENTITY, 1024, 0))
        assertNull(SlowSourceMonitor.arm(guard, true, ContentEncoding.GZIP, 1024, 0))
        //content-length 缺失时剩余量不可知，即使声明大小已知也不武装
        assertNull(SlowSourceMonitor.arm(guard, true, ContentEncoding.IDENTITY, -1, 0))
        assertNotNull(SlowSourceMonitor.arm(guard, true, ContentEncoding.IDENTITY, 1024, 0))
    }

    @Test
    fun `arm derives total size from the response when the declared size is unknown`() {
        val guard = SpeedGuard(expectedSize = -1, bandwidthPeak = { 0L }, maxConnections = 1)
        assertNotNull(SlowSourceMonitor.arm(guard, true, ContentEncoding.IDENTITY, 800, 200))
        //声明大小与响应长度均未知：无法推算总大小
        assertNull(SlowSourceMonitor.arm(guard, true, ContentEncoding.IDENTITY, -1, 200))
    }

    private companion object {
        const val KiB = 1024L
        const val MiB = 1024L * KiB
        const val GiB = 1024L * MiB
    }
}
