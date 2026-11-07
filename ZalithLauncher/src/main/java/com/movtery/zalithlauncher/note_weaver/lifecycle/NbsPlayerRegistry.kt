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

import com.movtery.zalithlauncher.note_weaver.audio.NbsPlayState
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlayerEngine
import java.util.concurrent.CopyOnWriteArrayList

/** 进程级活动播放器注册表 */
object NbsPlayerRegistry {
    private val engines = CopyOnWriteArrayList<NbsPlayerEngine>()

    fun register(engine: NbsPlayerEngine) {
        engines.addIfAbsent(engine)
    }

    fun unregister(engine: NbsPlayerEngine) {
        engines.remove(engine)
    }

    /** 暂停除 [current] 外所有正在发声的播放器 */
    fun pauseOthers(current: NbsPlayerEngine) {
        for (engine in engines) {
            if (engine !== current && engine.state.value.playState == NbsPlayState.PLAYING) {
                engine.pause()
            }
        }
    }
}