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

import androidx.annotation.FloatRange
import com.movtery.zalithlauncher.note_weaver.audio.effects.MasterEffectsConfig
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class NbsPlayState { IDLE, PLAYING, PAUSED, STOPPED }

/** 对外播放状态 */
data class NbsPlaybackState(
    val playState: NbsPlayState = NbsPlayState.IDLE,
    val naturalEnded: Boolean = false,
    val totalTicks: Int = 0,
    val currentTick: Int = 0,
    /** 是否启用谱面声明的曲内循环 */
    val loopEnabled: Boolean = false,
    /** 剩余循环次数；null = 未启用曲内循环，0 = 无限循环 */
    val loopRemaining: Int? = null,
    /** 成功解码的音源数 / 谱面解析到的音源总数（解码失败者播放时静音） */
    val decodedSamples: Int = 0,
    val totalSamples: Int = 0,
)

private const val TAG = "NbsPlayer"

/**
 * NBS 播放引擎门面
 */
class NbsPlayerEngine internal constructor(
    private val bank: InstrumentSampleBank,
    sink: NbsAudioSink
) {
    constructor(bank: InstrumentSampleBank) : this(bank, AudioTrackSink())

    private val _state = MutableStateFlow(NbsPlaybackState())
    val state: StateFlow<NbsPlaybackState> = _state.asStateFlow()

    private val _noteEvents = MutableStateFlow(NbsNotePlaybackEvent())
    val noteEvents: StateFlow<NbsNotePlaybackEvent> = _noteEvents.asStateFlow()

    private val mixer = NbsMixerThread(
        sink = sink,
        onState = { _state.value = it },
        onNoteEvent = { _noteEvents.value = it }
    )

    init {
        mixer.start()
    }

    /**
     * 装载谱面，同时预热音源缓存（同步解码）后提交装载命令
     * @param autoPlay 装载完成后是否立即播放
     */
    fun load(song: NbsSong, sounds: SoundResolution, autoPlay: Boolean = false) {
        // 便于排查谱面声明的自定义音色键位（名称与路径）
        if (song.customInstruments.isNotEmpty()) {
            val declared = song.customInstruments.joinToString { "[${it.index}] ${it.name} -> ${it.file}" }
            Logger.info(TAG, "custom instruments declared: $declared")
        }
        val samples = HashMap<Int, DecodedSample?>()
        for (sound in sounds.sounds) {
            samples[sound.instrument] = bank.getSample(sound)
        }
        Logger.info(TAG, "load ${song.title}: resolved=${sounds.sounds.size}, missing=${sounds.missing.size}, decoded=${samples.count { it.value != null }}, autoPlay=$autoPlay")
        mixer.submit(LoadCommand(buildTimeline(song, sounds.sounds.associateBy { it.instrument }), samples, autoPlay))
    }

    fun play() {
        mixer.submit(PlayCommand)
    }

    fun pause() {
        mixer.submit(PauseCommand)
    }

    fun seekTick(tick: Int) {
        val current = _state.value
        _state.value = current.copy(
            currentTick = tick.coerceIn(0, (current.totalTicks - 1).coerceAtLeast(0))
        )
        mixer.submit(SeekCommand(tick))
    }

    /** 是否启用谱面声明的曲内循环，无曲内循环的谱面不会被强制循环 */
    fun setLoopEnabled(enabled: Boolean) {
        mixer.submit(SetLoopEnabledCommand(enabled))
    }

    /** 设置主音量 */
    fun setVolume(@FloatRange(0.0, 1.0) volume: Float) {
        mixer.submit(VolumeCommand(volume))
    }

    /** 整体替换母线效果台配置 */
    fun setEffects(config: MasterEffectsConfig) {
        mixer.submit(SetEffectsCommand(config))
    }

    fun release() {
        mixer.submit(ReleaseCommand)
        mixer.requestStop()
        try {
            mixer.join(2000)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}