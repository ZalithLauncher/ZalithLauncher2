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

package com.movtery.zalithlauncher.note_weaver.controller

import androidx.annotation.FloatRange
import com.movtery.zalithlauncher.game.path.getGameHome
import com.movtery.zalithlauncher.note_weaver.audio.AssetIndexBank
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlayState
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlaybackState
import com.movtery.zalithlauncher.note_weaver.audio.SoundResolution
import com.movtery.zalithlauncher.note_weaver.audio.effects.MasterEffectsConfig
import com.movtery.zalithlauncher.note_weaver.format.NbsParser
import com.movtery.zalithlauncher.note_weaver.format.NbsSong
import com.movtery.zalithlauncher.note_weaver.lifecycle.ActivityNbsPlayer
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "NbsController"
private const val LIBRARY_DIR_NAME = "nbs_music"
private const val NBS_SUFFIX = ".nbs"

/** 播放器可恢复错误 */
sealed interface NbsPlayerError {
    /** 谱面解析失败 */
    data class ParseFailed(val fileName: String, val reason: String) : NbsPlayerError

    /** 谱面装载失败 */
    data class LoadFailed(val fileName: String, val reason: String) : NbsPlayerError
}

/**
 * NBS 播放器的控制器
 */
class NbsPlayerController(private val player: ActivityNbsPlayer) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _library = MutableStateFlow<List<File>>(emptyList())
    val library: StateFlow<List<File>> = _library.asStateFlow()

    /** 可用音源索引版本 */
    private val _sourceVersions = MutableStateFlow<List<String>>(emptyList())
    val sourceVersions: StateFlow<List<String>> = _sourceVersions.asStateFlow()

    /** 指定音源版本 */
    private val _selectedSourceVersion = MutableStateFlow<String?>(null)
    val selectedSourceVersion: StateFlow<String?> = _selectedSourceVersion.asStateFlow()

    private val _selectedSong = MutableStateFlow<NbsSong?>(null)
    val selectedSong: StateFlow<NbsSong?> = _selectedSong.asStateFlow()

    /** 当前谱面的音源收集结果 */
    private val _soundResolution = MutableStateFlow<SoundResolution?>(null)
    val soundResolution: StateFlow<SoundResolution?> = _soundResolution.asStateFlow()

    /** 最近的播放器错误 */
    private val _error = MutableStateFlow<NbsPlayerError?>(null)
    val error: StateFlow<NbsPlayerError?> = _error.asStateFlow()

    val playback: StateFlow<NbsPlaybackState> get() = player.state

    /** 母线效果台当前配置 */
    private val _effects = MutableStateFlow(MasterEffectsConfig())
    val effects: StateFlow<MasterEffectsConfig> = _effects.asStateFlow()

    private var loadedFile: File? = null

    /** 选曲代际与串行装载锁，防止慢速完成的旧选曲在新选曲之后提交 */
    private val loadGeneration = AtomicInteger(0)
    private val loadMutex = Mutex()

    /** 扫描曲库目录 */
    fun refreshLibrary() {
        scope.launch {
            val dir = File(PathManager.DIR_FILES_EXTERNAL, LIBRARY_DIR_NAME)
            val songs = dir.walkTopDown()
                .filter { it.isFile && it.name.endsWith(NBS_SUFFIX, ignoreCase = true) }
                .toList()
                .sortedBy { it.name.lowercase() }
            _library.value = songs
        }
    }

    /** 刷新可用索引版本标记 */
    fun refreshSourceVersions() {
        scope.launch {
            _sourceVersions.value = AssetIndexBank.listTaggedIndexes(getGameHome()).map { it.versionId }
        }
    }

    /** 指定音源版本 */
    fun setSourceVersion(versionId: String?) {
        _selectedSourceVersion.value = versionId
        val file = loadedFile
        if (file != null) {
            selectSong(
                file = file,
                autoPlay = playback.value.playState == NbsPlayState.PLAYING
            )
        }
    }

    /**
     * 选曲
     * @param autoPlay 选择曲目后是否自动播放
     */
    fun selectSong(file: File, autoPlay: Boolean = true) {
        val generation = loadGeneration.incrementAndGet()
        scope.launch {
            loadMutex.withLock {
                if (loadGeneration.get() != generation) return@withLock
                val song = try {
                    NbsParser.parse(file)
                } catch (e: Exception) {
                    Logger.warning(TAG, "parse failed: ${file.name} (${e.message})")
                    if (loadGeneration.get() == generation) {
                        _error.value = NbsPlayerError.ParseFailed(file.name, e.message.orEmpty())
                    }
                    return@withLock
                }
                val sounds = try {
                    AssetIndexBank.resolve(
                        needed = song.usedInstruments,
                        gameHome = getGameHome(),
                        pinnedVersion = _selectedSourceVersion.value,
                        customInstruments = song.customInstruments.filter {
                            it.index in song.usedCustomInstrumentIndices
                        }
                    )
                } catch (e: Exception) {
                    Logger.warning(TAG, "sound resolution failed: ${file.name} (${e.message})")
                    if (loadGeneration.get() == generation) {
                        _error.value = NbsPlayerError.LoadFailed(file.name, e.message.orEmpty())
                    }
                    return@withLock
                }
                if (loadGeneration.get() != generation) return@withLock
                try {
                    player.load(song, sounds, autoPlay)
                    if (loadGeneration.get() == generation) {
                        loadedFile = file
                        _selectedSong.value = song
                        _error.value = null
                        _soundResolution.value = sounds
                    }
                } catch (e: Exception) {
                    Logger.warning(TAG, "load failed: ${file.name} (${e.message})")
                    if (loadGeneration.get() == generation) {
                        _error.value = NbsPlayerError.LoadFailed(file.name, e.message.orEmpty())
                    }
                }
            }
        }
    }

    fun play() = player.play()

    fun pause() = player.pause()

    /** 重播 */
    fun replay() {
        player.seekTick(0)
        player.play()
    }

    fun seekTick(tick: Int) = player.seekTick(tick)

    /** 是否启用谱面声明的曲内循环 */
    fun setLoopEnabled(enabled: Boolean) = player.setLoopEnabled(enabled)

    /** 设置主音量 */
    fun setVolume(@FloatRange(0.0, 1.0) volume: Float) = player.setVolume(volume)

    /** 整体替换母线效果台配置 */
    fun setEffects(config: MasterEffectsConfig) {
        _effects.value = config
        player.setEffects(config)
    }

    /** 释放控制层自身资源 */
    fun dispose() {
        scope.cancel()
    }
}