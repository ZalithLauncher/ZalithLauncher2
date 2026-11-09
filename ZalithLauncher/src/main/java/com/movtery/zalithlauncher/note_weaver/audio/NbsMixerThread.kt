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

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

private const val TAG = "NbsMixer"

/** 遥测聚合窗口：20 块 = 1 秒一条 */
private const val TELEMETRY_BLOCKS = 20

/**
 * NBS 混音引擎的执行线程：单线程编排 [NbsMixerCore]（调度与混音）与 [NbsAudioSink]（物理输出），
 * 控制命令经并发队列投递、本线程单点消费。
 * 开播先于写入（新轨道以空缓冲启动，避免路由激活期间预写缓冲被设备丢弃）；
 * 自然播完后等缓冲排空再暂停设备，曲尾余音不被截断。
 */
internal class NbsMixerThread(
    private val sink: NbsAudioSink,
    onState: (NbsPlaybackState) -> Unit,
    onNoteEvent: (NbsNotePlaybackEvent) -> Unit = {},
    maxVoices: Int = NbsMixerCore.DEFAULT_MAX_VOICES
) : Thread("NbsMixer") {
    private val commands = LinkedBlockingQueue<PlayerCommand>()

    @Volatile
    private var running = true

    internal val core = NbsMixerCore(onState, maxVoices, sink.capacityFrames, onNoteEvent)

    private val pcmBuffer = ShortArray(SongTimeline.BLOCK_FRAMES * SongTimeline.CHANNELS)

    // 渲染健康遥测（1 秒一条）：块耗时分布、并发峰值、缓冲深度下沿
    private var telemetryBlocks = 0
    private var telemetryCostNs = 0L
    private var telemetryCostMaxNs = 0L
    private var telemetryVoicesPeak = 0
    private var telemetryLeadMin = Long.MAX_VALUE

    fun submit(command: PlayerCommand) {
        when (command) {
            is SetEffectsCommand -> commands.removeIf { it is SetEffectsCommand }
            is VolumeCommand -> commands.removeIf { it is VolumeCommand }
            else -> Unit
        }
        commands.put(command)
    }

    fun requestStop() {
        running = false
        interrupt()
    }

    override fun run() {
        try {
            // 音频渲染线程提权，UI/后台线程繁忙时不被抢占，避免缓冲耗尽断流
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        } catch (_: Exception) {
        }

        try {
            while (running) {
                if (core.isPlaying) {
                    drainCommands()
                    if (!core.isPlaying) continue
                    // 先开播再写入：新轨道以空缓冲启动，音频路由激活期间不存在可被设备
                    // 丢弃的预写数据（已开播的轨道上这是廉价空操作），随后阻塞写自然节流
                    sink.ensureStarted()
                    val renderStart = System.nanoTime()
                    core.renderBlock(pcmBuffer)
                    val renderCostNs = System.nanoTime() - renderStart
                    sink.writeBlocking(pcmBuffer, SongTimeline.BLOCK_FRAMES)
                    core.consumedFrames = sink.consumedFrames
                    core.emitState()
                    collectTelemetry(renderCostNs)
                } else {
                    // 自然播完后：等实际写入设备的音频排空再暂停设备
                    if (sink.started && sink.consumedFrames >= core.outputFrames) {
                        sink.pause()
                        core.consumedFrames = sink.consumedFrames
                        core.emitState()
                    }
                    val command = try {
                        commands.poll(200, TimeUnit.MILLISECONDS)
                    } catch (_: InterruptedException) {
                        null // requestStop 的 interrupt：循环条件会接住退出
                    }
                    if (command != null) applyCommand(command)
                }
            }
        } catch (_: InterruptedException) {
            currentThread().interrupt()
        } finally {
            sink.release()
        }
    }

    private fun drainCommands() {
        while (true) {
            val command = commands.poll() ?: return
            applyCommand(command)
            if (!core.isPlaying) return
        }
    }

    private fun collectTelemetry(renderCostNs: Long) {
        telemetryCostNs += renderCostNs
        if (renderCostNs > telemetryCostMaxNs) telemetryCostMaxNs = renderCostNs
        if (core.voices.size > telemetryVoicesPeak) telemetryVoicesPeak = core.voices.size
        val lead = core.writtenFrames - core.consumedFrames
        if (lead < telemetryLeadMin) telemetryLeadMin = lead
        if (++telemetryBlocks < TELEMETRY_BLOCKS) return
//        val tick = core.timeline?.tickOfFrame(core.songFrame) ?: 0
//        Logger.info(
//            TAG,
//            "render avg=${"%.1f".format(telemetryCostNs / 1e6 / telemetryBlocks)}ms " +
//                "max=${"%.1f".format(telemetryCostMaxNs / 1e6)}ms | " +
//                "voices=$telemetryVoicesPeak budget=${core.voiceBudget} | " +
//                "lead min=${"%.0f".format(telemetryLeadMin / 48.0)}ms | " +
//                "tick=$tick skipped=${core.skippedEvents}"
//        )
        telemetryBlocks = 0
        telemetryCostNs = 0L
        telemetryCostMaxNs = 0L
        telemetryVoicesPeak = 0
        telemetryLeadMin = Long.MAX_VALUE
    }

    private fun applyCommand(command: PlayerCommand) {
        if (command is ReleaseCommand) {
            requestStop()
            return
        }
        when (core.handleCommand(command)) {
            SinkOp.NONE -> Unit
            SinkOp.PAUSE -> sink.pause()
            SinkOp.FLUSH -> {
                sink.pause()
                sink.flush()
            }
        }
    }
}