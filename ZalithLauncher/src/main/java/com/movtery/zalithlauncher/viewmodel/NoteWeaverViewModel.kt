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
import com.movtery.noteweaver.audio.effects.MasterEffectsConfig
import com.movtery.noteweaver.controller.NbsLibraryEntry
import com.movtery.noteweaver.controller.NbsPlaybackCoordinator
import com.movtery.noteweaver.controller.NbsPlayerController
import com.movtery.noteweaver.diagnostics.NoteWeaverLogger
import com.movtery.noteweaver.platform.android.AndroidNbsPlayerFactory
import com.movtery.noteweaver.platform.android.lifecycle.ActivityNbsPlayer
import com.movtery.noteweaver.provider.minecraft.MinecraftSoundProvider
import com.movtery.noteweaver.provider.minecraft.MinecraftSoundProviderConfig
import com.movtery.zalithlauncher.filemanager.FileManagerLauncher
import com.movtery.zalithlauncher.game.path.getGameHome
import com.movtery.zalithlauncher.note_weaver.NoteWeaverConfig
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath
import java.io.File

private object NoteWeaverAndroidLogger : NoteWeaverLogger {
    override fun info(tag: String, message: String) = Logger.info(tag, message)
    override fun warning(tag: String, message: String) = Logger.warning(tag, message)
}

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
    lateinit var coordinator: NbsPlaybackCoordinator
        private set
    lateinit var soundProvider: MinecraftSoundProvider
        private set

    var operation by mutableStateOf<NoteWeaverOperation>(NoteWeaverOperation.None)
        private set

    var playbackMode by mutableStateOf(NoteWeaverConfig.loadPlaybackMode())
        private set
    var volume by mutableFloatStateOf(NoteWeaverConfig.loadVolume())
        private set
    var effects by mutableStateOf(NoteWeaverConfig.loadEffects())
        private set

    /** NBS 曲库目录 */
    val libraryDirectory: File = File(PathManager.DIR_FILES_EXTERNAL, LIBRARY_DIR_NAME)

    fun attach(activity: ComponentActivity) {
        if (::player.isInitialized) {
            player.rebind(activity)
            return
        }
        val bank = AndroidNbsPlayerFactory.createSampleBank(
            diskCacheDirectory = File(PathManager.DIR_CACHE, PCM_CACHE_DIR_NAME).absolutePath.toPath(),
            logger = NoteWeaverAndroidLogger
        )
        player = ActivityNbsPlayer.create(
            owner = activity,
            sampleBank = bank,
            logger = NoteWeaverAndroidLogger
        )
        soundProvider = MinecraftSoundProvider(
            initialConfig = MinecraftSoundProviderConfig(
                gameHome = File(getGameHome()).absolutePath.toPath()
            ),
            logger = NoteWeaverAndroidLogger
        )
        controller = NbsPlayerController(
            player = player,
            soundProvider = soundProvider,
            libraryDirectory = libraryDirectory.absolutePath.toPath(),
            parentScope = viewModelScope
        )
        coordinator = NbsPlaybackCoordinator(
            controller = controller,
            parentScope = viewModelScope,
            initialMode = playbackMode
        )
        controller.setVolume(volume)
        controller.setEffects(effects)

        viewModelScope.launch {
            coordinator.state.collect { state ->
                if (state.playbackMode != playbackMode) {
                    playbackMode = state.playbackMode
                    NoteWeaverConfig.savePlaybackMode(playbackMode)
                }
            }
        }
        viewModelScope.launch {
            controller.state.collect { state ->
                volume = state.volume
                effects = state.effects
            }
        }
    }

    fun openPlayer() {
        if (operation != NoteWeaverOperation.None) return
        operation = NoteWeaverOperation.Player
        refreshLibrary()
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
        if (controller.state.value.selectedSong != null) {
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
        libraryDirectory.apply { mkdirs() }
        FileManagerLauncher.launch(
            context = context,
            rootPath = PathManager.DIR_FILES_EXTERNAL.absolutePath,
            currentPath = libraryDirectory.absolutePath,
            logsDir = PathManager.getLauncherLogsDir(context).absolutePath
        )
    }

    /**
     * 刷新曲库；同时按当前游戏目录更新音源 provider 配置。
     * 游戏路径的持久化加载晚于 VMActivity 的 attach，provider 不能在 attach 时固化路径。
     */
    fun refreshLibrary() {
        soundProvider.updateConfig(MinecraftSoundProviderConfig(gameHome = File(getGameHome()).absolutePath.toPath()))
        controller.refreshLibrary()
    }

    fun clearError() = coordinator.clearError()

    /** 播放/暂停；未选曲时由协调器从曲库第一首开始 */
    fun playPause() = coordinator.playPause()

    /** 选择并播放歌曲 */
    fun selectSong(entry: NbsLibraryEntry) = coordinator.selectSong(entry)

    /** 切换并播放上一首 */
    fun previousSong() = coordinator.previousSong()

    /** 切换并播放下一首 */
    fun nextSong() = coordinator.nextSong()

    /** 轮切播放模式（顺序/随机/单曲重复/曲内循环），持久化跟随协调器状态 */
    fun cyclePlaybackMode() = coordinator.cyclePlaybackMode()

    /** @see NbsPlayerController.setVolume */
    fun updateVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
        coordinator.setVolume(volume)
    }

    /** 保存当前设定的音量 */
    fun saveVolume() = NoteWeaverConfig.saveVolume(volume)

    /** @see NbsPlayerController.setEffects */
    fun updateEffects(config: MasterEffectsConfig) {
        effects = config
        coordinator.setEffects(config)
    }

    /** 保存当前设定的效果器 */
    fun saveEffects() = NoteWeaverConfig.saveEffects(effects)

    override fun onCleared() {
        if (::coordinator.isInitialized) coordinator.dispose()
        if (::controller.isInitialized) controller.dispose()
        if (::player.isInitialized) player.release()
    }

    private companion object {
        const val LIBRARY_DIR_NAME = "nbs_music"
        const val PCM_CACHE_DIR_NAME = "note_weaver_pcm"
    }
}