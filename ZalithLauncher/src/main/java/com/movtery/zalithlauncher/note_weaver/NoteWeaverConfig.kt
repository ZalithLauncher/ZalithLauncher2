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

package com.movtery.zalithlauncher.note_weaver

import com.movtery.noteweaver.NoteWeaverPlaybackMode
import com.movtery.noteweaver.audio.effects.MasterEffectsConfig
import com.tencent.mmkv.MMKV

object NoteWeaverConfig {
    private const val MMKV_ID = "note_weaver"
    private const val KEY_VOLUME = "volume"
    private const val KEY_PLAYBACK_MODE = "playback_mode"
    private const val KEY_FILTER_ENABLED = "filter_enabled"
    private const val KEY_LOWPASS = "lowpass_hz"
    private const val KEY_HIGHPASS = "highpass_hz"
    private const val KEY_ECHO_ENABLED = "echo_enabled"
    private const val KEY_ECHO_DELAY = "echo_delay_ms"
    private const val KEY_ECHO_FEEDBACK = "echo_feedback"
    private const val KEY_ECHO_WET = "echo_wet"
    private const val KEY_REVERB_ENABLED = "reverb_enabled"
    private const val KEY_REVERB_ROOM = "reverb_room"
    private const val KEY_REVERB_DAMPING = "reverb_damping"
    private const val KEY_REVERB_WET = "reverb_wet"

    private val mmkv: MMKV by lazy { MMKV.mmkvWithID(MMKV_ID, MMKV.SINGLE_PROCESS_MODE) }

    fun loadVolume(): Float = mmkv.decodeFloat(KEY_VOLUME, 1f).coerceIn(0f, 1f)

    fun saveVolume(volume: Float) {
        mmkv.putFloat(KEY_VOLUME, volume.coerceIn(0f, 1f))
    }

    fun loadPlaybackMode(): NoteWeaverPlaybackMode {
        val name = mmkv.decodeString(KEY_PLAYBACK_MODE)
        return name?.let { runCatching { NoteWeaverPlaybackMode.valueOf(it) }.getOrNull() }
            ?: NoteWeaverPlaybackMode.SEQUENTIAL
    }

    fun savePlaybackMode(mode: NoteWeaverPlaybackMode) {
        mmkv.putString(KEY_PLAYBACK_MODE, mode.name)
    }

    fun loadEffects(): MasterEffectsConfig {
        val defaults = MasterEffectsConfig()
        return MasterEffectsConfig(
            filter = defaults.filter.copy(
                enabled = mmkv.decodeBool(KEY_FILTER_ENABLED, defaults.filter.enabled),
                lowpassHz = mmkv.decodeFloat(KEY_LOWPASS, defaults.filter.lowpassHz),
                highpassHz = mmkv.decodeFloat(KEY_HIGHPASS, defaults.filter.highpassHz)
            ),
            echo = defaults.echo.copy(
                enabled = mmkv.decodeBool(KEY_ECHO_ENABLED, defaults.echo.enabled),
                delayMs = mmkv.decodeFloat(KEY_ECHO_DELAY, defaults.echo.delayMs),
                feedback = mmkv.decodeFloat(KEY_ECHO_FEEDBACK, defaults.echo.feedback),
                wet = mmkv.decodeFloat(KEY_ECHO_WET, defaults.echo.wet)
            ),
            reverb = defaults.reverb.copy(
                enabled = mmkv.decodeBool(KEY_REVERB_ENABLED, defaults.reverb.enabled),
                roomSize = mmkv.decodeFloat(KEY_REVERB_ROOM, defaults.reverb.roomSize),
                damping = mmkv.decodeFloat(KEY_REVERB_DAMPING, defaults.reverb.damping),
                wet = mmkv.decodeFloat(KEY_REVERB_WET, defaults.reverb.wet)
            )
        )
    }

    fun saveEffects(config: MasterEffectsConfig) {
        mmkv.putBoolean(KEY_FILTER_ENABLED, config.filter.enabled)
        mmkv.putFloat(KEY_LOWPASS, config.filter.lowpassHz)
        mmkv.putFloat(KEY_HIGHPASS, config.filter.highpassHz)
        mmkv.putBoolean(KEY_ECHO_ENABLED, config.echo.enabled)
        mmkv.putFloat(KEY_ECHO_DELAY, config.echo.delayMs)
        mmkv.putFloat(KEY_ECHO_FEEDBACK, config.echo.feedback)
        mmkv.putFloat(KEY_ECHO_WET, config.echo.wet)
        mmkv.putBoolean(KEY_REVERB_ENABLED, config.reverb.enabled)
        mmkv.putFloat(KEY_REVERB_ROOM, config.reverb.roomSize)
        mmkv.putFloat(KEY_REVERB_DAMPING, config.reverb.damping)
        mmkv.putFloat(KEY_REVERB_WET, config.reverb.wet)
    }
}
