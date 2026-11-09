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

import com.movtery.zalithlauncher.note_weaver.format.NbsInstrument
import com.movtery.zalithlauncher.note_weaver.format.NbsNote
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 单个音符的混音事件 */
class NoteEvent(
    /** 谱面时间线内的起始帧 */
    val frame: Long,
    /** 有声层按原始层号升序映射的 UI 槽位 */
    val layerSlot: Int,
    /** 有声层总数 */
    val layerCount: Int,
    /** @see NbsNote.instrument */
    val instrument: Int,
    /** @see NbsNote.key */
    val key: Int,
    /** @see NbsNote.pitchCents */
    val pitchCents: Int,
    /** 自定义乐器的基准键位偏移（inst.key - 45），原版音色时恒为 0 */
    val semitoneOffset: Int,
    val gainL: Float,
    val gainR: Float
)

/**
 * 谱面的扁平化播放时间线
 *
 * 音符按 tick 分桶，帧位置由逐 tick 速度（含 v5 引入的 Tempo Changer 变速）累积推导
 */
class SongTimeline internal constructor(
    val eventsByTick: Array<Array<NoteEvent>?>,
    val lengthTicks: Int,
    val layerCount: Int,
    /** tick 起始帧前缀和（长度 lengthTicks+1）：变速谱面的 tick 时长逐段不同 */
    val tickFrames: LongArray,
    val loopEnabled: Boolean,
    val loopStartFrame: Long,
    val maxLoopCount: Int,
    val endFrame: Long
) {
    /** tick 的起始帧（tick 钳制到 [0, lengthTicks]） */
    fun frameOfTick(tick: Int): Long = tickFrames[tick.coerceIn(0, lengthTicks)]

    /** 帧所在的 tick（帧恰为某 tick 起始帧时返回该 tick，结果在 [0, lengthTicks-1]） */
    fun tickOfFrame(frame: Long): Int {
        var low = 0
        var high = lengthTicks - 1
        var tick = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (tickFrames[mid] <= frame) {
                tick = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return tick
    }

    companion object {
        const val OUTPUT_RATE = 48_000
        const val CHANNELS = 2
        const val BLOCK_FRAMES = 2_400 // 50ms @48kHz
        const val TAIL_FRAMES = OUTPUT_RATE // 曲尾干声最短余音 1s，效果尾音可继续延长
    }
}

/**
 * 每个 tick 开始时的速度，末尾元素保存曲尾速度，供播放与时间显示共用。
 * Tempo Changer 自所在 tick 起生效，同 tick 按层顺序取最后一条。
 */
internal fun buildTickTempos(song: NbsSong): FloatArray {
    val baseTempo = if (song.tempo >= 0.25f) song.tempo else {
        Logger.warning("NbsTimeline", "invalid tempo ${song.tempo} in '${song.title}', clamped to 0.25")
        0.25f
    }
    val length = song.lengthTicks.coerceAtLeast(0)
    // 记录变速器的“音色”ID
    val changerSlots = song.customInstruments
        .filter { it.name.equals(TEMPO_CHANGER_NAME, ignoreCase = true) }
        .map { NbsInstrument.VANILLA_COUNT + it.index }
        .toSet()
    val tempoChanges = HashMap<Int, Float>()
    // NBS 按层顺序触发同 tick 的变速音符，最后一条生效
    for (layer in song.layers.values.sortedBy { it.index }) {
        for ((tick, note) in layer.notes) {
            if (tick !in 0..<length) continue
            if (note.instrument in changerSlots) {
                tempoChanges[tick] = (abs(note.pitchCents.toLong()) / 15).toFloat().coerceAtLeast(0.25f)
            }
        }
    }
    val tickTempos = FloatArray(length + 1)
    var tempo = baseTempo
    for (tick in 0 until length) {
        tempoChanges[tick]?.let { tempo = it }
        tickTempos[tick] = tempo
    }
    tickTempos[length] = tempo
    return tickTempos
}

/**
 * 把谱面展平为混音时间线
 */
internal fun buildTimeline(song: NbsSong, sounds: Map<Int, InstrumentSound> = emptyMap()): SongTimeline {
    val length = song.lengthTicks.coerceAtLeast(0)
    val tickTempos = buildTickTempos(song)
    // 逐 tick 前缀和：变速音符所在的 tick 即用新速度推进
    val tickFrames = LongArray(length + 1)
    var framePos = 0.0
    for (tick in 0 until length) {
        framePos += SongTimeline.OUTPUT_RATE / tickTempos[tick].toDouble()
        tickFrames[tick + 1] = framePos.toLong()
    }
    val endFrame = tickFrames[length]

    // 记录变速器的“音色”ID
    val changerSlots = song.customInstruments
        .filter { it.name.equals(TEMPO_CHANGER_NAME, ignoreCase = true) }
        .map { NbsInstrument.VANILLA_COUNT + it.index }
        .toSet()

    val orderedLayers = song.layers.values
        // 过滤无音符或所有音符为无声音符的层
        .filter { layer -> layer.volume != 0 && layer.notes.values.any { it.velocity != 0 } }
        .sortedBy { it.index }
    // 逐音符建事件
    val buckets = arrayOfNulls<ArrayList<NoteEvent>>(length)
    val customByKey = song.customInstruments.associateBy { it.index }
    orderedLayers.forEachIndexed { layerSlot, layer ->
        for ((tick, note) in layer.notes) {
            if (tick !in 0..<length) continue

            val instrumentId = note.instrument
            if (instrumentId in changerSlots) continue // 变速器只改速不发声

            val semitoneOffset: Int = if (instrumentId in 0 until NbsInstrument.VANILLA_COUNT) {
                0
            } else {
                val customIndex = instrumentId - NbsInstrument.VANILLA_COUNT
                if ((NbsInstrument.VANILLA_COUNT + customIndex) !in sounds) continue
                customByKey[customIndex]?.let { it.key - 45 } ?: 0
            }

            // 无声音符不建事件，不占混音开销
            // NBW 上发布工程没有封面，都是谱面截图，所以很多创作者就这么塞无声字符画像素画了
            val gain = note.velocity / 100.0 * (layer.volume / 100.0)
            if (gain == 0.0) continue

            val pan = if (layer.panning == 100) note.panning else (layer.panning + note.panning) / 2
            val normalized = (pan - 100) / 100.0 // -1=左 0=居中 1=右
            val angle = (normalized + 1) * PI / 4.0
            val gainL = cos(angle).toFloat()
            val gainR = sin(angle).toFloat()
            val gainLFinal = (gainL * gain).toFloat()
            val gainRFinal = (gainR * gain).toFloat()

            val events = buckets[tick] ?: ArrayList<NoteEvent>(4).also { buckets[tick] = it }
            events.add(
                NoteEvent(
                    frame = tickFrames[tick],
                    layerSlot = layerSlot,
                    layerCount = orderedLayers.size,
                    instrument = instrumentId,
                    key = note.key,
                    pitchCents = note.pitchCents,
                    semitoneOffset = semitoneOffset,
                    gainL = gainLFinal,
                    gainR = gainRFinal
                )
            )

//            // 同参数音符合并：同 tick 同乐器/键位/音高的音符增益相加为单事件，
//            // 与多 voice 线性叠加数学等价，可把堆叠同名音符的混音开销压回单 voice
//            val mergeKey = NoteMergeKey(instrumentId, note.key, note.pitchCents, semitoneOffset)
//            val bucket = buckets[tick] ?: HashMap<NoteMergeKey, NoteEvent>(8).also { buckets[tick] = it }
//            val existing = bucket[mergeKey]
//
//            bucket[mergeKey] = if (existing == null) {
//                NoteEvent(
//                    frame = tickFrames[tick],
//                    instrument = instrumentId,
//                    key = note.key,
//                    pitchCents = note.pitchCents,
//                    semitoneOffset = semitoneOffset,
//                    gainL = gainLFinal,
//                    gainR = gainRFinal
//                )
//            } else {
//                NoteEvent(
//                    frame = existing.frame,
//                    instrument = instrumentId,
//                    key = note.key,
//                    pitchCents = note.pitchCents,
//                    semitoneOffset = semitoneOffset,
//                    gainL = existing.gainL + gainLFinal,
//                    gainR = existing.gainR + gainRFinal
//                )
//            }
        }
    }
    return SongTimeline(
        eventsByTick = Array(buckets.size) { i -> buckets[i]?.toTypedArray() },
        lengthTicks = length,
        layerCount = orderedLayers.size,
        tickFrames = tickFrames,
        loopEnabled = song.loop,
        loopStartFrame = tickFrames[song.loopStartTick.coerceIn(0, length)].coerceIn(0L, endFrame),
        maxLoopCount = song.maxLoopCount,
        endFrame = endFrame
    )
}

/**
 * 特殊自定义乐器
 *
 * 音符的音高字段驱动曲中变速（floor(abs(pitch))/15 tps）
 */
private const val TEMPO_CHANGER_NAME = "Tempo Changer"

// 同 tick 音符合并键：完全一致的发声参数才可合并
//private data class NoteMergeKey(
//    val instrument: Int,
//    val key: Int,
//    val pitchCents: Int,
//    val semitoneOffset: Int
//)