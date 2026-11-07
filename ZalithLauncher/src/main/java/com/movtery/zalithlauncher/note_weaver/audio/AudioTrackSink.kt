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

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.movtery.zalithlauncher.utils.logging.Logger

/**
 * 基于 AudioTrack(MODE_STREAM) 的 PCM 输出
 *
 * 缓冲取若干混音块与系统最小缓冲的较大者，用于吸收混音线程的短时抢占与系统管线抖动。
 * 播放头为 int 且会回绕，消费游标按无符号 32 位差值累计。
 */
private const val TAG = "NbsAudioSink"

internal class AudioTrackSink(
    private val bufferBlocks: Int = 8
) : NbsAudioSink {
    private var track: AudioTrack? = null

    /** 满缓冲稳态深度（帧），实际缓冲建立后按真实 buffer 更新 */
    override var capacityFrames: Long = SongTimeline.BLOCK_FRAMES * 2L * bufferBlocks
        private set

    /** 播放头累计（int 回绕已折算） */
    private var consumed = 0L
    private var lastHead = 0
    private var lastUnderruns = 0

    @Volatile
    override var started: Boolean = false
        private set

    override val consumedFrames: Long
        get() {
            track?.let { updateConsumed(it) }
            return consumed
        }

    override fun writeBlocking(pcm: ShortArray, frameCount: Int): Int {
        val t = ensureTrack() ?: return frameCount
        var offset = 0
        val total = frameCount * SongTimeline.CHANNELS
        while (offset < total) {
            val written = t.write(pcm, offset, total - offset, AudioTrack.WRITE_BLOCKING)
            if (written < 0) {
                Logger.warning(TAG, "AudioTrack.write error: $written, dropping rest of block")
                break
            }
            offset += written
        }
        updateConsumed(t)
        // underrun 观测：缓冲耗尽计数增长说明混音线程供数跟不上（或系统管线抖动）
        val underruns = runCatching { t.underrunCount }.getOrDefault(lastUnderruns)
        if (underruns > lastUnderruns) {
            Logger.warning(TAG, "AudioTrack underrun x${underruns - lastUnderruns} (total $underruns): buffer starved")
            lastUnderruns = underruns
        }
        return offset / SongTimeline.CHANNELS
    }

    override fun ensureStarted() {
        val t = ensureTrack() ?: return
        if (!started) {
            // 播放启动失败（如音频服务暂不可用）不置位，下一块写入前自动重试
            if (runCatching { t.play() }.isSuccess) started = true
        }
    }

    override fun pause() {
        val t = track ?: return
        if (started) {
            runCatching { t.pause() }
            started = false
        }
    }

    override fun flush() {
        val t = track ?: return
        pause()
        runCatching { t.flush() }
        // flush 后播放头行为无保证：以当前读数为新基准，消费游标归零
        lastHead = runCatching { t.playbackHeadPosition }.getOrDefault(0)
        consumed = 0L
        lastUnderruns = runCatching { t.underrunCount }.getOrDefault(0)
    }

    override fun release() {
        track?.let { t ->
            runCatching { t.pause() }
            runCatching { t.flush() }
            runCatching { t.release() }
        }
        track = null
        started = false
        consumed = 0L
        lastHead = 0
        lastUnderruns = 0
    }

    private fun updateConsumed(t: AudioTrack) {
        val head = runCatching { t.playbackHeadPosition }.getOrDefault(lastHead)
        val delta = (head - lastHead).toLong() and 0xFFFFFFFFL
        // 正常每次调用推进约一个混音块；远超即设备侧跳过了缓冲内容（如路由激活吞掉预写数据）
        if (delta > SongTimeline.BLOCK_FRAMES * 4L) {
            Logger.warning(TAG, "playback head jumped $delta frames (~${delta / 48}ms): device skipped buffered audio")
        }
        consumed += delta
        lastHead = head
    }

    private fun ensureTrack(): AudioTrack? {
        track?.let { return it }
        val blockBytes = SongTimeline.BLOCK_FRAMES * 2 * SongTimeline.CHANNELS
        val minBuffer = AudioTrack.getMinBufferSize(
            SongTimeline.OUTPUT_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferBytes = maxOf(minBuffer, blockBytes * bufferBlocks)
        return try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SongTimeline.OUTPUT_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufferBytes)
                .build()
                .also {
                    Logger.info(TAG, "AudioTrack created: buffer=${bufferBytes}B (min=${minBuffer}B)")
                    capacityFrames = bufferBytes / 4L // s16 立体声每帧 4 字节
                    track = it
                }
        } catch (e: Exception) {
            Logger.warning(TAG, "failed to create AudioTrack: ${e.message}")
            null
        }
    }
}
