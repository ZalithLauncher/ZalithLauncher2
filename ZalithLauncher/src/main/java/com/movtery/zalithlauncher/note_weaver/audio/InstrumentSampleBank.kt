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

package com.movtery.zalithlauncher.note_weaver.audio

import com.movtery.zalithlauncher.utils.logging.Logger

private const val TAG = "NbsSampleBank"

/** 乐器音源缓存 */
class InstrumentSampleBank(
    /** 缓存 PCM 数据总字节上限 */
    private val maxCacheBytes: Long = DEFAULT_MAX_CACHE_BYTES,
    private val decoder: NbsSampleDecoder = MediaCodecSampleDecoder
) {
    private class CacheEntry(
        val key: String,
        val sample: DecodedSample,
        val bytes: Long,
        var lastUse: Long
    )

    private val cache = HashMap<String, CacheEntry>()
    private var totalBytes = 0L
    private var useCounter = 0L

    /**
     * 取乐器音源
     * @return 解码失败返回 null 且不缓存，缓存键为文件路径；
     *         自定义乐器 ID 仅谱面内有效，不能做键
     */
    @Synchronized
    fun getSample(sound: InstrumentSound): DecodedSample? {
        val key = sound.file.absolutePath
        cache[key]?.let { entry ->
            entry.lastUse = ++useCounter
            return entry.sample
        }
        val decoded = decoder.decode(sound.file)
        if (decoded == null) {
            Logger.warning(TAG, "decode failed: instrument=${sound.instrument} <- ${sound.file.absolutePath}")
            return null
        }
        Logger.info(TAG, "decoded instrument=${sound.instrument}: ${decoded.pcm.size} frames @${decoded.sampleRate}Hz from ${sound.file.absolutePath}")
        val bytes = decoded.pcm.size.toLong() * FLOAT_BYTES
        cache[key] = CacheEntry(key, decoded, bytes, ++useCounter)
        totalBytes += bytes
        evictOverCapacity()
        return decoded
    }

    /** 清空缓存 */
    @Synchronized
    fun clear() {
        cache.clear()
        totalBytes = 0
    }

    private fun evictOverCapacity() {
        if (totalBytes <= maxCacheBytes) return
        for (entry in cache.values.sortedBy { it.lastUse }) {
            if (totalBytes <= maxCacheBytes) break
            // 刚取用的样本自身超限时保留它，避免刚解码就被驱逐
            if (entry.lastUse == useCounter) break
            cache.remove(entry.key)
            totalBytes -= entry.bytes
        }
    }

    private companion object {
        const val FLOAT_BYTES = 4
        const val DEFAULT_MAX_CACHE_BYTES = 32L * 1024 * 1024 // 32MB
    }
}
