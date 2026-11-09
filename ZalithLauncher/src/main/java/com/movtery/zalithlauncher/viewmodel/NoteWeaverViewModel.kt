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

package com.movtery.zalithlauncher.viewmodel

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.movtery.zalithlauncher.filemanager.FileManagerLauncher
import com.movtery.zalithlauncher.note_weaver.NoteWeaverConfig
import com.movtery.zalithlauncher.note_weaver.NoteWeaverPlaybackMode
import com.movtery.zalithlauncher.note_weaver.audio.NbsPlayState
import com.movtery.zalithlauncher.note_weaver.audio.effects.MasterEffectsConfig
import com.movtery.zalithlauncher.note_weaver.controller.NbsLibraryEntry
import com.movtery.zalithlauncher.note_weaver.controller.NbsPlayerController
import com.movtery.zalithlauncher.note_weaver.lifecycle.ActivityNbsPlayer
import com.movtery.zalithlauncher.path.PathManager
import kotlinx.coroutines.launch
import kotlin.random.Random

sealed interface NoteWeaverOperation {
    data object None : NoteWeaverOperation
    data object Player : NoteWeaverOperation
    data object PlayerEffects : NoteWeaverOperation
    data object PlayerSongInfo : NoteWeaverOperation
}

class NoteWeaverViewModel : ViewModel() {
    lateinit var player: ActivityNbsPlayer
        private set
    lateinit var controller: NbsPlayerController
        private set

    var operation by mutableStateOf<NoteWeaverOperation>(NoteWeaverOperation.None)
        private set

    var playbackMode by mutableStateOf(NoteWeaverConfig.loadPlaybackMode())
        private set

    var volume by mutableFloatStateOf(NoteWeaverConfig.loadVolume())
        private set

    var effects by mutableStateOf(NoteWeaverConfig.loadEffects())
        private set

    private val random = Random.Default
    private val shuffleBag = mutableListOf<NbsLibraryEntry>()
    private val shuffleHistory = mutableListOf<NbsLibraryEntry>()
    private val shufflePlayedPaths = mutableSetOf<String>()
    private var shuffleHistoryIndex = -1

    private data class ShuffleTarget(
        val entry: NbsLibraryEntry,
        val fromHistory: Boolean
    )

    fun attach(activity: ComponentActivity) {
        if (::player.isInitialized) {
            player.rebind(activity)
            return
        }
        player = ActivityNbsPlayer.attach(activity)
        controller = NbsPlayerController(player)
        controller.setVolume(volume)
        controller.setEffects(effects)
        controller.setLoopEnabled(playbackMode == NoteWeaverPlaybackMode.SONG_LOOP)

        viewModelScope.launch {
            controller.library.collect(::reconcileShuffleBag)
        }
        viewModelScope.launch {
            var previous = controller.playback.value
            controller.playback.collect { state ->
                val completed = previous.playState == NbsPlayState.PLAYING &&
                    state.playState == NbsPlayState.STOPPED &&
                    state.naturalEnded
                previous = state
                if (completed && controller.loadingFile.value == null) onNaturalFinished()
            }
        }
    }

    fun openPlayer() {
        if (operation != NoteWeaverOperation.None) return
        operation = NoteWeaverOperation.Player
        controller.refreshLibrary()
    }

    fun closePlayer() {
        operation = NoteWeaverOperation.None
    }

    /** 打开效果器 */
    fun openEffects() {
        operation = NoteWeaverOperation.PlayerEffects
    }

    /** 打开歌曲信息对话框 */
    fun openSongInfo() {
        if (controller.selectedSong.value != null) {
            operation = NoteWeaverOperation.PlayerSongInfo
        }
    }

    /** 打开播放器 */
    fun showPlayer() {
        operation = NoteWeaverOperation.Player
    }

    fun handleBack(): Boolean {
        if (operation == NoteWeaverOperation.None) return false
        operation = if (operation == NoteWeaverOperation.Player) {
            NoteWeaverOperation.None
        } else {
            NoteWeaverOperation.Player
        }
        return true
    }

    /** 切换到文件管理器打开 nbs 曲库目录 */
    fun importNBS(context: Context) {
        val songDir = controller.libraryDirectory().apply { mkdirs() }
        FileManagerLauncher.launch(
            context = context,
            rootPath = PathManager.DIR_FILES_EXTERNAL.absolutePath,
            currentPath = songDir.absolutePath,
            logsDir = PathManager.DIR_LAUNCHER_LOGS.absolutePath
        )
    }

    /** @see NbsPlayerController.refreshLibrary */
    fun refreshLibrary() = controller.refreshLibrary()

    /** @see NbsPlayerController.clearError */
    fun clearError() = controller.clearError()

    /** 播放/暂停 */
    fun playPause() {
        if (controller.selectedSong.value == null) {
            // 当前不存在正在播放的歌曲，选择列表内的第一首歌开始播放
            controller.library.value.firstOrNull()?.let(::selectSong)
            return
        }
        if (controller.playback.value.playState == NbsPlayState.PLAYING) {
            controller.pause()
        } else {
            controller.play()
        }
    }

    /** 选择并播放歌曲 */
    fun selectSong(entry: NbsLibraryEntry) {
        if (controller.selectedFile.value?.absolutePath == entry.file.absolutePath) return
        if (playbackMode == NoteWeaverPlaybackMode.SHUFFLE) { // 随机播放
            trimShuffleForward()
            shuffleHistory += entry
            shuffleHistoryIndex = shuffleHistory.lastIndex
            shufflePlayedPaths += entry.path()
            shuffleBag.removeAll { it.path() == entry.path() }
        }
        loadTarget(entry, automatic = false)
    }

    /** 切换并播放上一首 */
    fun previousSong() {
        if (controller.library.value.isEmpty()) return
        // 随机播放状态，读取历史的上一首
        if (playbackMode == NoteWeaverPlaybackMode.SHUFFLE) {
            while (shuffleHistoryIndex > 0) {
                val target = shuffleHistory[--shuffleHistoryIndex]
                if (target.isValid()) {
                    loadTarget(target, automatic = false)
                    return
                }
            }
            return
        }
        val entries = controller.library.value
        val currentIndex = entries.indexOfFirst { it.path() == controller.selectedFile.value?.absolutePath }
        val target = if (currentIndex < 0) { // 当前歌曲是第一首
            entries.last() // 轮播到最后一首
        } else {
            entries[(currentIndex - 1 + entries.size) % entries.size]
        }
        loadTarget(target, automatic = false)
    }

    /** 切换并播放下一首 */
    fun nextSong() {
        if (controller.library.value.isEmpty()) return
        when (playbackMode) {
            NoteWeaverPlaybackMode.SHUFFLE -> {
                nextShuffleTarget()?.let { target ->
                    loadTarget(target.entry, automatic = false)
                }
            }
            else -> {
                sequentialTarget(
                    wrap = true,
                    anchorPath = controller.selectedFile.value?.absolutePath
                )?.let {
                    loadTarget(it, automatic = false)
                }
            }
        }
    }

    /**
     * 轮切播放模式
     * @see NoteWeaverPlaybackMode
     */
    fun cyclePlaybackMode() {
        val newMode = playbackMode.next()
        playbackMode = newMode
        NoteWeaverConfig.savePlaybackMode(newMode)
        controller.setLoopEnabled(newMode == NoteWeaverPlaybackMode.SONG_LOOP)
        if (newMode == NoteWeaverPlaybackMode.SHUFFLE) {
            resetShuffleSession()
        } else {
            clearShuffleSession()
        }
    }

    /** @see NbsPlayerController.setVolume */
    fun updateVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
        controller.setVolume(volume)
    }

    /** 保存当前设定的音量 */
    fun saveVolume() = NoteWeaverConfig.saveVolume(volume)

    /** @see NbsPlayerController.setEffects */
    fun updateEffects(config: MasterEffectsConfig) {
        effects = config
        controller.setEffects(config)
    }

    /** 保存当前设定的效果器 */
    fun saveEffects() = NoteWeaverConfig.saveEffects(effects)

    private fun onNaturalFinished() {
        when (playbackMode) {
            NoteWeaverPlaybackMode.SEQUENTIAL,
            NoteWeaverPlaybackMode.SHUFFLE -> advanceAutomatically()
            NoteWeaverPlaybackMode.REPEAT_ONE -> controller.replay()
            NoteWeaverPlaybackMode.SONG_LOOP -> Unit
        }
    }

    private fun advanceAutomatically(
        attempt: Int = 0,
        anchorPath: String? = controller.selectedFile.value?.absolutePath
    ) {
        when (playbackMode) {
            NoteWeaverPlaybackMode.SEQUENTIAL -> {
                val target = sequentialTarget(wrap = false, anchorPath = anchorPath) ?: return
                loadTarget(target, automatic = true, attempt = attempt)
            }
            NoteWeaverPlaybackMode.SHUFFLE -> {
                val target = nextShuffleTarget() ?: return
                loadTarget(target.entry, automatic = true, attempt = attempt)
            }
            NoteWeaverPlaybackMode.REPEAT_ONE -> if (attempt == 0) controller.replay()
            NoteWeaverPlaybackMode.SONG_LOOP -> Unit
        }
    }

    private fun sequentialTarget(wrap: Boolean, anchorPath: String?): NbsLibraryEntry? {
        val entries = controller.library.value
        if (entries.isEmpty()) return null
        val anchorIndex = entries.indexOfFirst { it.path() == anchorPath }
        if (anchorIndex < 0) return entries.first()
        val nextIndex = anchorIndex + 1
        return when {
            nextIndex < entries.size -> entries[nextIndex]
            wrap -> entries.first()
            else -> null
        }
    }

    private fun loadTarget(entry: NbsLibraryEntry, automatic: Boolean, attempt: Int = 0) {
        controller.selectSong(
            entry = entry,
            autoPlay = true,
            loopEnabled = playbackMode == NoteWeaverPlaybackMode.SONG_LOOP,
            onResult = { success ->
                viewModelScope.launch {
                    if (success) {
                        controller.setLoopEnabled(playbackMode == NoteWeaverPlaybackMode.SONG_LOOP)
                    } else if (automatic) {
                        val maxAttempts = controller.library.value.size
                        if (attempt + 1 < maxAttempts) {
                            advanceAutomatically(attempt + 1, entry.path())
                        }
                    }
                }
            }
        )
    }

    private fun resetShuffleSession() {
        clearShuffleSession()
        currentEntry()?.let { current ->
            shuffleHistory += current
            shuffleHistoryIndex = 0
            shufflePlayedPaths += current.path()
        }
        shuffleBag += controller.library.value
            .filterNot { it.path() in shufflePlayedPaths }
            .shuffled(random)
    }

    private fun clearShuffleSession() {
        shuffleBag.clear()
        shuffleHistory.clear()
        shufflePlayedPaths.clear()
        shuffleHistoryIndex = -1
    }

    private fun reconcileShuffleBag(entries: List<NbsLibraryEntry>) {
        if (playbackMode != NoteWeaverPlaybackMode.SHUFFLE) return
        val validPaths = entries.mapTo(mutableSetOf()) { it.path() }
        shuffleBag.removeAll { it.path() !in validPaths || it.path() in shufflePlayedPaths }
        val pendingPaths = shuffleBag.mapTo(mutableSetOf()) { it.path() }
        entries.forEach { entry ->
            if (entry.path() !in shufflePlayedPaths && entry.path() !in pendingPaths) {
                shuffleBag.add(random.nextInt(shuffleBag.size + 1), entry)
                pendingPaths += entry.path()
            }
        }
    }

    private fun nextShuffleTarget(): ShuffleTarget? {
        while (shuffleHistoryIndex < shuffleHistory.lastIndex) {
            val target = shuffleHistory[++shuffleHistoryIndex]
            if (target.isValid()) return ShuffleTarget(target, fromHistory = true)
        }
        if (shuffleBag.isEmpty()) refillShuffleBag()
        while (shuffleBag.isNotEmpty()) {
            val target = shuffleBag.removeAt(0)
            if (!target.isValid()) continue
            trimShuffleForward()
            shuffleHistory += target
            shuffleHistoryIndex = shuffleHistory.lastIndex
            shufflePlayedPaths += target.path()
            return ShuffleTarget(target, fromHistory = false)
        }
        return null
    }

    private fun refillShuffleBag() {
        val currentPath = controller.selectedFile.value?.absolutePath
        shufflePlayedPaths.clear()
        currentPath?.let(shufflePlayedPaths::add)
        var candidates = controller.library.value.filterNot { it.path() == currentPath }
        if (candidates.isEmpty() && controller.library.value.size == 1) {
            candidates = controller.library.value
        }
        shuffleBag += candidates.shuffled(random)
    }

    private fun trimShuffleForward() {
        if (shuffleHistoryIndex >= 0 && shuffleHistoryIndex < shuffleHistory.lastIndex) {
            shuffleHistory.subList(shuffleHistoryIndex + 1, shuffleHistory.size).clear()
        }
    }

    private fun currentEntry(): NbsLibraryEntry? {
        val file = controller.selectedFile.value ?: return null
        val song = controller.selectedSong.value ?: return null
        return NbsLibraryEntry(file, song)
    }

    private fun NbsLibraryEntry.path(): String = file.absolutePath

    private fun NbsLibraryEntry.isValid(): Boolean =
        controller.library.value.any { it.path() == path() }

    override fun onCleared() {
        if (::player.isInitialized) player.release()
        if (::controller.isInitialized) controller.dispose()
    }
}