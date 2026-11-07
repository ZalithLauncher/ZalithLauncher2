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

package com.movtery.zalithlauncher.note_weaver.format

/**
 * 解析后的 NBS 谱面
 */
class NbsSong(
    /**
     * 谱面格式版本
     * 0 = 旧格式，1-5 = OpenNBS 版本号
     */
    val version: Int,
    /** 有效 tick 数：最后一个音符所在 tick + 1 */
    val lengthTicks: Int,
    /** 头部声明的层数（含空层） */
    val layerCount: Int,
    /** 歌曲名 */
    val title: String,
    /** 作者名 */
    val author: String? = null,
    /** 原作者名 */
    val originalAuthor: String? = null,
    /** 歌曲描述 */
    val description: String? = null,
    /** 导入的 .mid/.schematic 文件名 */
    val importedFrom: String? = null,
    /** 每秒 tick 数（速度） */
    val tempo: Float,
    /** v4+：是否循环播放 */
    val loop: Boolean,
    /** v4+：最大循环次数，0 = 无限循环 */
    val maxLoopCount: Int,
    /** v4+：循环回卷的目标 tick */
    val loopStartTick: Int,
    /** 含音符的层（键为层下标，层元数据取自 footer，缺省用默认值） */
    val layers: Map<Int, NbsLayer>,
    /** 谱面内声明的自定义乐器 */
    val customInstruments: List<NbsCustomInstrument>
) {
    /** 谱面用到的NBS原版乐器集合 */
    val usedInstruments: Set<NbsInstrument> by lazy {
        buildSet {
            layers.values.forEach { layer ->
                layer.notes.values.forEach { note ->
                    NbsInstrument.fromId(note.instrument)?.let { add(it) }
                }
            }
        }
    }

    /** 谱面实际使用的自定义乐器下标集合 */
    val usedCustomInstrumentIndices: Set<Int> by lazy {
        buildSet {
            layers.values.forEach { layer ->
                layer.notes.values.forEach { note ->
                    if (note.instrument >= NbsInstrument.VANILLA_COUNT) {
                        add(note.instrument - NbsInstrument.VANILLA_COUNT)
                    }
                }
            }
        }
    }
}

/**
 * 谱面中的一层，可以理解为一条音轨
 */
class NbsLayer(
    val index: Int,
    val name: String,
    /** 音量 0-100 */
    val volume: Int,
    /** 声像 0=左、100=居中、200=右 */
    val panning: Int,
    /** 该层的以 tick 下标的音符表 */
    val notes: Map<Int, NbsNote>
)

/**
 * 单个音符
 */
class NbsNote(
    /**
     * 乐器
     * 0-15 为原版乐器，>=16 指向自定义乐器
     * @see NbsInstrument
     * @see NbsCustomInstrument
     */
    val instrument: Int,
    /** 键位 0-87（33 对应 原版音符盒 pitch 0） */
    val key: Int,
    /** 音符力度 0-100（v4+；更旧谱面恒为 100） */
    val velocity: Int,
    /** 音符声像 0=左、100=居中、200=右（v4+；更旧谱面恒为 100） */
    val panning: Int,
    /** 细分音高，单位音分（v4+，±1200） */
    val pitchCents: Int
)