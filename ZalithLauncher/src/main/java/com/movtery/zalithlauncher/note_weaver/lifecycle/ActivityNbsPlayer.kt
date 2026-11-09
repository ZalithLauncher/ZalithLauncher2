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

package com.movtery.zalithlauncher.note_weaver.lifecycle

import androidx.activity.ComponentActivity
import androidx.annotation.FloatRange
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.movtery.zalithlauncher.note_weaver.audio.InstrumentSampleBank
import com.movtery.zalithlauncher.note_weaver.audio.NbsNotePlaybackEvent
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlayState
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlaybackState
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlayerEngine
import com.movtery.zalithlauncher.note_weaver.audio.SoundResolution
import com.movtery.zalithlauncher.note_weaver.audio.effects.MasterEffectsConfig
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ActivityNbsPlayer private constructor(
    private val engine: NbsPlayerEngine
) : DefaultLifecycleObserver {
    val state: StateFlow<NbsPlaybackState> get() = engine.state
    val noteEvents: StateFlow<NbsNotePlaybackEvent> get() = engine.noteEvents

    @Volatile
    private var pausedByLifecycle = false

    init {
        NbsPlayerRegistry.register(engine)
    }

    /** @see NbsPlayerEngine.load */
    fun load(song: NbsSong, sounds: SoundResolution, autoPlay: Boolean = false) =
        engine.load(song, sounds, autoPlay)

    /** @see NbsPlayerEngine.play */
    fun play() = engine.play()

    /** @see NbsPlayerEngine.pause */
    fun pause() {
        engine.pause()
        pausedByLifecycle = false
    }

    /** @see NbsPlayerEngine.seekTick */
    fun seekTick(tick: Int) = engine.seekTick(tick)

    /** @see NbsPlayerEngine.setLoopEnabled */
    fun setLoopEnabled(enabled: Boolean) = engine.setLoopEnabled(enabled)

    /** @see NbsPlayerEngine.setVolume */
    fun setVolume(@FloatRange(0.0, 1.0) volume: Float) = engine.setVolume(volume)

    /** @see NbsPlayerEngine.setEffects */
    fun setEffects(config: MasterEffectsConfig) = engine.setEffects(config)

    /** 重新挂载生命周期 */
    fun rebind(activity: ComponentActivity) {
        activity.bindPlayer(this)
    }

    /** 释放播放器*/
    fun release() {
        NbsPlayerRegistry.unregister(engine)
        engine.release()
    }

    override fun onStart(owner: LifecycleOwner) {
        if (pausedByLifecycle) {
            engine.play()
            pausedByLifecycle = false
        }
    }

    override fun onStop(owner: LifecycleOwner) {
        if (engine.state.value.playState == NbsPlayState.PLAYING) {
            engine.pause()
            pausedByLifecycle = true
        }
    }

    companion object {
        private val sharedBank by lazy { InstrumentSampleBank() }

        fun attach(activity: ComponentActivity): ActivityNbsPlayer {
            val player = ActivityNbsPlayer(NbsPlayerEngine(sharedBank))
            activity.bindPlayer(player)
            return player
        }

        // 挂载生命周期观察，并在 Activity 作用域内监听播放状态以独占发声
        private fun ComponentActivity.bindPlayer(player: ActivityNbsPlayer) {
            lifecycle.addObserver(player)
            lifecycleScope.launch {
                player.state.collect { state ->
                    if (state.playState == NbsPlayState.PLAYING) {
                        NbsPlayerRegistry.pauseOthers(player.engine)
                    }
                }
            }
        }
    }
}