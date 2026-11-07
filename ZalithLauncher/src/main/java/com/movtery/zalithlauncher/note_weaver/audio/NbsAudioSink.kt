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

/**
 * PCM 输出设备抽象
 *
 * 混音线程把渲染好的交错立体声 s16 块推给设备，设备实现自行管理缓冲与播放头。
 * **全部方法只由混音线程调用。**
 */
internal interface NbsAudioSink {
    /** 已写入且已被设备播完的帧数（单调递增，实现需处理播放头回绕） */
    val consumedFrames: Long

    /**
     * 满缓冲时的稳态深度（帧）
     * 写入与消费游标的正常最大差值，墙钟锚定的参考提前量
     */
    val capacityFrames: Long

    /** 设备是否已开播 */
    val started: Boolean

    /**
     * 阻塞写入 [frameCount] 帧交错立体声 s16
     * 设备不可用时丢弃数据并返回 [frameCount]
     */
    fun writeBlocking(pcm: ShortArray, frameCount: Int): Int

    /** 开始播放（缓冲内已有数据时立即续播） */
    fun ensureStarted()

    /** 暂停 */
    fun pause()

    /** 暂停并丢弃缓冲，随后的写入视为新流起点 */
    fun flush()

    /** 释放设备，**之后所有调用必须是安全的空操作** */
    fun release()
}