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
import com.movtery.zalithlauncher.note_weaver.audio.SongTimeline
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

data class NbsLibraryEntry(
    val file: File,
    val song: NbsSong
)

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

    private val _library = MutableStateFlow<List<NbsLibraryEntry>>(emptyList())
    val library: StateFlow<List<NbsLibraryEntry>> = _library.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** 可用音源索引版本 */
    private val _sourceVersions = MutableStateFlow<List<String>>(emptyList())
    val sourceVersions: StateFlow<List<String>> = _sourceVersions.asStateFlow()

    /** 指定音源版本 */
    private val _selectedSourceVersion = MutableStateFlow<String?>(null)
    val selectedSourceVersion: StateFlow<String?> = _selectedSourceVersion.asStateFlow()

    private val _selectedSong = MutableStateFlow<NbsSong?>(null)
    val selectedSong: StateFlow<NbsSong?> = _selectedSong.asStateFlow()

    private val _selectedFile = MutableStateFlow<File?>(null)
    val selectedFile: StateFlow<File?> = _selectedFile.asStateFlow()

    private val _loadingFile = MutableStateFlow<File?>(null)
    val loadingFile: StateFlow<File?> = _loadingFile.asStateFlow()

    /** 当前谱面的音源收集结果 */
    private val _soundResolution = MutableStateFlow<SoundResolution?>(null)
    val soundResolution: StateFlow<SoundResolution?> = _soundResolution.asStateFlow()

    /** 最近的播放器错误 */
    private val _error = MutableStateFlow<NbsPlayerError?>(null)
    val error: StateFlow<NbsPlayerError?> = _error.asStateFlow()

    val playback: StateFlow<NbsPlaybackState> get() = player.state

    private val _timeline = MutableStateFlow<SongTimeline?>(null)
    /** 当前谱面的播放时间线 */
    val timeline: StateFlow<SongTimeline?> = _timeline.asStateFlow()

    /** 母线效果台当前配置 */
    private val _effects = MutableStateFlow(MasterEffectsConfig())
    val effects: StateFlow<MasterEffectsConfig> = _effects.asStateFlow()

    private var loadedEntry: NbsLibraryEntry? = null

    /** 选曲代际与串行装载锁，防止慢速完成的旧选曲在新选曲之后提交 */
    private val loadGeneration = AtomicInteger(0)
    private val loadMutex = Mutex()
    private val refreshGeneration = AtomicInteger(0)

    fun libraryDirectory(): File = File(PathManager.DIR_FILES_EXTERNAL, LIBRARY_DIR_NAME)

    /** 扫描曲库目录并预先解析全部有效谱面 */
    fun refreshLibrary() {
        val generation = refreshGeneration.incrementAndGet()
        scope.launch {
            if (refreshGeneration.get() == generation) _isRefreshing.value = true
            val dir = libraryDirectory().apply { mkdirs() }
            val files = dir.walkTopDown()
                .filter { it.isFile && it.name.endsWith(NBS_SUFFIX, ignoreCase = true) }
                .toList()
                .sortedBy { it.name.lowercase() }
            val songs = files.mapNotNull { file ->
                try {
                    NbsLibraryEntry(file, NbsParser.parse(file))
                } catch (e: Exception) {
                    Logger.warning(TAG, "parse failed: ${file.name} (${e.message})")
                    null
                }
            }
            if (refreshGeneration.get() == generation) {
                _library.value = songs
                _isRefreshing.value = false
            }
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
        loadedEntry?.let { entry ->
            selectSong(
                entry = entry,
                autoPlay = playback.value.playState == NbsPlayState.PLAYING,
                loopEnabled = playback.value.loopEnabled
            )
        }
    }

    /**
     * 选曲
     * @param autoPlay 选择曲目后是否自动播放
     * @param loopEnabled 是否启用谱面声明的曲内循环
     * @param onResult 最新一次选曲成功或失败的回调；被后续选曲取代时不回调
     */
    fun selectSong(
        entry: NbsLibraryEntry,
        autoPlay: Boolean = true,
        loopEnabled: Boolean = false,
        onResult: (Boolean) -> Unit = {},
    ) {
        val generation = loadGeneration.incrementAndGet()
        _loadingFile.value = entry.file
        scope.launch {
            loadMutex.withLock {
                if (loadGeneration.get() != generation) return@withLock
                val song = entry.song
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
                    Logger.warning(TAG, "sound resolution failed: ${entry.file.name} (${e.message})")
                    if (loadGeneration.get() == generation) {
                        _loadingFile.value = null
                        _error.value = NbsPlayerError.LoadFailed(entry.file.name, e.message.orEmpty())
                        onResult(false)
                    }
                    return@withLock
                }
                if (loadGeneration.get() != generation) return@withLock
                try {
                    _timeline.value = player.load(song, sounds, autoPlay)
                    player.setLoopEnabled(loopEnabled)
                    if (loadGeneration.get() == generation) {
                        loadedEntry = entry
                        _selectedSong.value = song
                        _selectedFile.value = entry.file
                        _loadingFile.value = null
                        _error.value = null
                        _soundResolution.value = sounds
                        onResult(true)
                    }
                } catch (e: Exception) {
                    Logger.warning(TAG, "load failed: ${entry.file.name} (${e.message})")
                    if (loadGeneration.get() == generation) {
                        _loadingFile.value = null
                        _error.value = NbsPlayerError.LoadFailed(entry.file.name, e.message.orEmpty())
                        onResult(false)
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

    /** 定位后按面板约定始终继续播放 */
    fun seekTick(tick: Int) {
        player.seekTick(tick)
        player.play()
    }

    /** 是否启用谱面声明的曲内循环 */
    fun setLoopEnabled(enabled: Boolean) = player.setLoopEnabled(enabled)

    /** 设置主音量 */
    fun setVolume(@FloatRange(0.0, 1.0) volume: Float) = player.setVolume(volume)

    /** 整体替换母线效果台配置 */
    fun setEffects(config: MasterEffectsConfig) {
        _effects.value = config
        player.setEffects(config)
    }

    /** 清除错误内容 */
    fun clearError() {
        _error.value = null
    }

    /** 释放控制层自身资源 */
    fun dispose() {
        scope.cancel()
    }
}