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

import com.movtery.zalithlauncher.utils.file.formatFileSize
import java.io.IOException
import java.util.Locale
import kotlin.collections.ArrayDeque

/**
 * 慢速源判定的输入参数，由批下载路径按文件构造并传给 [Fetcher.downloadFile]。
 * @param expectedSize 文件声明大小；≤0 表示未知，退回响应头派生
 * @param bandwidthPeak 用户带宽水平代理（批级总速率的滑动窗口峰值）；≤0 表示尚无样本，此时仅绝对时长墙生效
 * @param maxConnections 批级并发上限，用于放大相对判据的倍数余量
 */
class SpeedGuard(
    val expectedSize: Long,
    val bandwidthPeak: () -> Long,
    val maxConnections: Int
)

/** 当前候选源速率长期不划算，主动放弃并切换下一候选源（不消耗重试次数） */
class SlowSourceException internal constructor(message: String) : IOException(message)

/**
 * 单次下载尝试的滑窗速率监视器：在读循环里内联采样（每收到一个数据块喂一次 [observe]），
 * 不开异步时钟。窗口均值即"当前速率"；窗口未满不判定，兼作宽限期以避开慢启动。
 * 判定不划算的两个独立条件，任一成立即触发：
 * 主判据——预估耗时超过"以带宽峰值全速下载本文件"耗时的 max(64, 2×并发上限) 倍；
 * 兜底判据——预估耗时超过 max(文件大小 ÷ 100KiB/s, 90s) 的绝对时长墙，
 * 对超大文件等价于"持续低于 100KiB/s 即不划算"的速率底线（不设时间上限，
 * 合法的长耗时大文件不会被误判），并解决峰值退化为本连接自身速率时的自参考失明。
 */
internal class SlowSourceMonitor(
    private val totalSize: Long,
    private val bandwidthPeak: () -> Long,
    private val maxConnections: Int,
    private val fileName: String = "",
    private val sourceLabel: String = "",
    private val windowNanos: Long = DEFAULT_WINDOW_NANOS,
    private val nanoTime: () -> Long = System::nanoTime
) {
    private data class Sample(val atNanos: Long, var cumulativeBytes: Long)

    private val samples = ArrayDeque<Sample>()
    private var firstSampleAt = -1L
    private var lastPeakAt = -1L
    private var cachedPeak = 0L

    /** 最近一次判定的完整输入与输出，供快照日志与异常信息使用 */
    var lastRateBytesPerSec = 0.0
        private set
    var lastEtaSeconds = 0.0
        private set
    private var lastPeak = 0L
    private var lastKFactor = 0L
    private var lastMainThreshold = Double.NaN
    private var lastWall = 0.0
    private var lastRemainingBytes = 0L

    /** 触发判定的判据：main=相对峰值带宽，wall=绝对时长墙 */
    var firedBy: String? = null
        private set

    /** 每收到一个数据块调用一次；返回 true 表示该源不划算，应切换下一候选源 */
    fun observe(cumulativeBytes: Long, remainingBytes: Long): Boolean {
        val now = nanoTime()
        if (firstSampleAt < 0L) firstSampleAt = now
        //合并过密的样本：高速连接每 32KB 就喂一次，不合并会让窗口内堆积数万条样本
        val last = samples.lastOrNull()
        if (last != null && now - last.atNanos < SAMPLE_COALESCE_NANOS) {
            last.cumulativeBytes = cumulativeBytes
        } else {
            samples.addLast(Sample(now, cumulativeBytes))
        }
        while (samples.size > 1 && now - samples.first().atNanos > windowNanos) {
            samples.removeFirst()
        }

        val oldest = samples.first()
        val span = now - oldest.atNanos
        val moved = cumulativeBytes - oldest.cumulativeBytes
        //窗口内零移动视为速率 0、耗时无限大：持续滴漏或停滞同样不划算
        val rate = if (span > 0 && moved > 0) moved * NANOS_PER_SECOND / span else 0.0
        val eta = if (rate > 0.0) remainingBytes / rate else Double.POSITIVE_INFINITY
        //峰值样本本身每秒才更新一次，读侧缓存 250ms 即可，避免每个数据块都进同步块
        val peak = if (lastPeakAt >= 0L && now - lastPeakAt < PEAK_CACHE_NANOS) {
            cachedPeak
        } else {
            val sampled = bandwidthPeak()
            cachedPeak = sampled
            lastPeakAt = now
            sampled
        }
        val kFactor = maxOf(MIN_K_FACTOR, 2L * maxConnections)
        val mainThreshold = if (peak > 0L) kFactor * totalSize.toDouble() / peak else Double.NaN
        val wall = timeWallSeconds(totalSize)
        lastRateBytesPerSec = rate
        lastEtaSeconds = eta
        lastPeak = peak
        lastKFactor = kFactor
        lastMainThreshold = mainThreshold
        lastWall = wall
        lastRemainingBytes = remainingBytes

        if (now - firstSampleAt < windowNanos) return false
        if (remainingBytes < MIN_REMAINING_BYTES) return false

        if (peak > 0L && eta > mainThreshold) {
            firedBy = "main"
            return true
        }
        if (eta > wall) {
            firedBy = "wall"
            return true
        }
        return false
    }

    /** 判定结果的完整分解，供异常信息与日志离线分析 */
    fun verdict(): String =
        "rate=${formatRate(lastRateBytesPerSec)}, eta=${formatSeconds(lastEtaSeconds)}, firedBy=$firedBy" +
                ", peak=${formatFileSize(lastPeak)}/s, K=$lastKFactor" +
                ", mainThr=${formatSeconds(lastMainThreshold)}, wall=${formatSeconds(lastWall)}" +
                ", remaining=${formatFileSize(lastRemainingBytes)}, total=${formatFileSize(totalSize)}" +
                ", file=$fileName, source=$sourceLabel"

    companion object {
        /** 采样窗口长度：窗口均值代表"持续低速" */
        private const val DEFAULT_WINDOW_NANOS = 5_000_000_000L

        /** 剩余字节低于该值时不再判定：换源重连的收益已盖不住成本 */
        private const val MIN_REMAINING_BYTES = 1024L * 1024L

        /** 相对判据倍数下限，实际取 max(64, 2×并发上限) */
        private const val MIN_K_FACTOR = 64L

        /** 采样合并粒度：同一粒度内的多次喂样只保留最新累计值 */
        private const val SAMPLE_COALESCE_NANOS = 100_000_000L

        /** 带宽峰值读取缓存：峰值样本每秒才更新一次，无需每个数据块都重新读取 */
        private const val PEAK_CACHE_NANOS = 250_000_000L

        /**
         * 绝对时长墙参考速率（100 KiB/s）：时长墙 = max(文件大小 ÷ 该速率, 90s)。
         * 不设上限——超过约 90MB 后它退化为"持续低于 100KiB/s 即不划算"的速率底线，
         * 文件越大墙越高，合法的长耗时大文件不会触墙
         */
        private const val WALL_RATE_BYTES_PER_SECOND = 100.0 * 1024.0
        private const val WALL_MIN_SECONDS = 90.0
        private const val NANOS_PER_SECOND = 1_000_000_000.0

        private fun timeWallSeconds(size: Long): Double =
            (size / WALL_RATE_BYTES_PER_SECOND).coerceAtLeast(WALL_MIN_SECONDS)

        private fun formatRate(bytesPerSec: Double): String = "${formatFileSize(bytesPerSec.toLong())}/s"

        private fun formatSeconds(seconds: Double): String = when {
            seconds.isNaN() -> "n/a"
            seconds.isInfinite() -> "inf"
            else -> String.format(Locale.US, "%.1fs", seconds)
        }

        /**
         * 判定本次尝试是否具备监控资格，不具备则返回 null：
         * 无判定参数、本次尝试不允许慢速中止（如最后一源的受限重连额度已用尽）、
         * 非 identity 编码或剩余量不可知（content-length 缺失）
         */
        fun arm(
            speedGuard: SpeedGuard?,
            allowSlowAbort: Boolean,
            contentEncoding: ContentEncoding,
            contentLength: Long,
            resumedBytes: Long,
            fileName: String = "",
            sourceLabel: String = ""
        ): SlowSourceMonitor? {
            if (speedGuard == null || !allowSlowAbort) return null
            if (contentEncoding != ContentEncoding.IDENTITY || contentLength < 0) return null
            val total = speedGuard.expectedSize.takeIf { it > 0 } ?: (resumedBytes + contentLength)
            if (total <= 0) return null
            return SlowSourceMonitor(total, speedGuard.bandwidthPeak, speedGuard.maxConnections, fileName, sourceLabel)
        }
    }
}
