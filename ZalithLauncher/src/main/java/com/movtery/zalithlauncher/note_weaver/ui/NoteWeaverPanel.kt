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

package com.movtery.zalithlauncher.note_weaver.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.constraintlayout.compose.ConstraintLayout
import androidx.constraintlayout.compose.Dimension
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.noteweaver.NoteWeaverPlaybackMode
import com.movtery.noteweaver.audio.NbsPlayState
import com.movtery.noteweaver.audio.NbsPlaybackState
import com.movtery.noteweaver.controller.NbsLibraryEntry
import com.movtery.noteweaver.controller.NbsPlayerError
import com.movtery.noteweaver.format.NbsSong
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.components.AppAlertDialog
import com.movtery.zalithlauncher.ui.components.fadeEdge
import com.movtery.zalithlauncher.ui.components.lazyScrollWithBar
import com.movtery.zalithlauncher.ui.components.verticalScrollWithBar
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import com.movtery.zalithlauncher.viewmodel.NoteWeaverOperation
import com.movtery.zalithlauncher.viewmodel.NoteWeaverViewModel
import kotlin.math.roundToInt

@Composable
fun NoteWeaverPanel(viewModel: NoteWeaverViewModel) {
    val operation = viewModel.operation
    BackHandler(
        enabled = operation != NoteWeaverOperation.None,
        onBack = viewModel::handleBack,
    )

    var showHelp by remember { mutableStateOf(false) }
    if (showHelp) {
        AppAlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(text = stringResource(R.string.generic_help)) },
            text = {
                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fadeEdge(state = scrollState)
                        .verticalScrollWithBar(state = scrollState),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(text = stringResource(R.string.note_weaver_help_text1))
                    Text(text = stringResource(R.string.note_weaver_help_text2))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(text = stringResource(R.string.note_weaver_help_text3))
                }
            },
            confirmButton = {
                Button(
                    onClick = { showHelp = false }
                ) {
                    Text(text = stringResource(R.string.generic_got_it))
                }
            }
        )
    }

    AnimatedVisibility(
        visible = operation != NoteWeaverOperation.None,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // 背景层
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = { viewModel.handleBack() }
                    )
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.92f),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 6.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        // 左侧分区
                        NoteWeaverLibrary(
                            modifier = Modifier
                                .width(300.dp)
                                .fillMaxHeight(),
                            viewModel = viewModel,
                            showHelp = { showHelp = true },
                        )

                        VerticalDivider()

                        // 右侧分区
                        NoteWeaverWorkspace(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            viewModel = viewModel,
                        )
                    }

                    // 关闭
                    IconButton(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(all = 8.dp),
                        onClick = viewModel::closePlayer
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = null,
                        )
                    }

                    // 效果器子对话框
                    InternalFakeDialog(
                        visible = operation == NoteWeaverOperation.PlayerEffects,
                        width = 0.7f,
                        onDismissRequest = viewModel::showPlayer
                    ) {
                        NoteWeaverEffects(
                            modifier = Modifier.fillMaxSize(),
                            viewModel = viewModel,
                        )
                    }

                    // 歌曲信息子对话框
                    InternalFakeDialog(
                        visible = operation == NoteWeaverOperation.PlayerSongInfo,
                        width = 0.62f,
                        onDismissRequest = viewModel::showPlayer
                    ) {
                        NoteWeaverSongInfo(
                            modifier = Modifier.fillMaxSize(),
                            viewModel = viewModel,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InternalFakeDialog(
    visible: Boolean,
    width: Float,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onDismissRequest
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(width)
                    .fillMaxHeight(0.88f)
                    // 防止穿透点击
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = {}
                    ),
                shape = MaterialTheme.shapes.extraLarge,
                color = cardColor(false),
                contentColor = onCardColor(),
                shadowElevation = 4.dp,
                content = content,
            )
        }
    }
}

@Composable
private fun NoteWeaverLibrary(
    viewModel: NoteWeaverViewModel,
    showHelp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.controller.state.collectAsStateWithLifecycle()
    val library = state.library
    val refreshing = state.isRefreshing
    val selectedFile = state.selectedFile
    val loadingFile = state.loadingFile
    val context = LocalContext.current

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .weight(1f),
                text = "Note Weaver", // 固定名称
                style = MaterialTheme.typography.titleLarge
            )

            IconButton(
                onClick = showHelp
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_help_outlined),
                    contentDescription = null,
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.fillMaxWidth()
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            when {
                library.isEmpty() && refreshing -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Text(
                            text = stringResource(R.string.note_weaver_scanning_songs),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                library.isEmpty() -> {
                    Text(
                        modifier = Modifier.fillMaxWidth(),
                        text = stringResource(R.string.note_weaver_no_songs),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                else -> {
                    val listState = rememberLazyListState()
                    LazyColumn(
                        modifier = Modifier
                            .fadeEdge(listState)
                            .lazyScrollWithBar(listState)
                            .fillMaxSize(),
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        items(library, key = { it.file.toString() }) { entry ->
                            SongLibraryItem(
                                entry = entry,
                                selected = selectedFile == entry.file,
                                loading = loadingFile == entry.file,
                                onClick = { viewModel.selectSong(entry) }
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                modifier = Modifier.weight(1f),
                onClick = {
                    viewModel.importNBS(context)
                }
            ) {
                Icon(
                    modifier = Modifier.size(18.dp),
                    painter = painterResource(R.drawable.ic_folder_filled),
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(text = stringResource(R.string.note_weaver_import_songs))
            }

            IconButton(
                onClick = viewModel::refreshLibrary,
                enabled = !refreshing
            ) {
                if (refreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = stringResource(R.string.note_weaver_refresh_library)
                    )
                }
            }
        }

        OutlinedButton(
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .padding(top = 4.dp, bottom = 8.dp)
                .fillMaxWidth(),
            onClick = viewModel::openEffects
        ) {
            Icon(
                modifier = Modifier.size(18.dp),
                painter = painterResource(R.drawable.ic_filter_alt_outlined),
                contentDescription = null
            )
            Spacer(Modifier.width(6.dp))
            Text(text = stringResource(R.string.note_weaver_effects))
        }
    }
}

@Composable
private fun SongLibraryItem(
    entry: NbsLibraryEntry,
    selected: Boolean,
    loading: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    modifier = Modifier.size(22.dp),
                    painter = painterResource(R.drawable.ic_music_note),
                    contentDescription = null
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = noteWeaverSongTitle(entry.song, entry.file),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    modifier = Modifier.alpha(0.7f),
                    text = noteWeaverAuthor(entry.song),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = noteWeaverLibraryDuration(entry.song),
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun NoteWeaverWorkspace(
    viewModel: NoteWeaverViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.controller.state.collectAsStateWithLifecycle()
    val song = state.selectedSong
    val selectedFile = state.selectedFile
    val timeline = state.timeline
    val error = state.error
    val library = state.library
    val playback by viewModel.controller.playback.collectAsStateWithLifecycle()

//    val resources = LocalResources.current
//    val coverBitmap = remember(resources) { decodePixelArt(resources, R.drawable.img_note_block) }

    ConstraintLayout(
        modifier = modifier.padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        val (info, controls, errorRef) = createRefs()

        // 音符下落效果层
        NoteWeaverFallStage(
            modifier = Modifier.fillMaxSize(),
            timeline = timeline,
            playback = playback,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .constrainAs(info) {
                    top.linkTo(parent.top, margin = 12.dp)
                    bottom.linkTo(controls.top, margin = 12.dp)
                    start.linkTo(parent.start, margin = 12.dp)
                    end.linkTo(parent.end, margin = 12.dp)
                    height = Dimension.fillToConstraints
                },
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(minOf(maxHeight, 200.dp)),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom
            ) {
//                Box(
//                    modifier = Modifier
//                        .fillMaxHeight()
//                        .aspectRatio(1f)
//                ) {
//                    Canvas(modifier = Modifier.fillMaxSize()) {
//                        val coverScale = max(size.width / coverBitmap.width, size.height / coverBitmap.height)
//                        val coverWidth = coverBitmap.width * coverScale
//                        val coverHeight = coverBitmap.height * coverScale
//                        translate((size.width - coverWidth) / 2f, (size.height - coverHeight) / 2f) {
//                            scale(coverScale, coverScale, pivot = Offset.Zero) {
//                                drawImage(
//                                    image = coverBitmap,
//                                    filterQuality = FilterQuality.None
//                                )
//                            }
//                        }
//                    }
//                }

                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(1f),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    // 歌曲名称
                    BasicText(
                        modifier = Modifier
//                            .padding(start = 4.dp)
                            .fillMaxWidth(),
                        text = song?.let { noteWeaverSongTitle(it, selectedFile) } ?: stringResource(R.string.note_weaver_no_song_selected),
                        style = MaterialTheme.typography.titleMedium.merge(
                            color = LocalContentColor.current,
                            lineHeight = (24.0 + 4.0).sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 16.sp,
                            maxFontSize = 30.sp,
                            stepSize = 1.sp
                        )
                    )

                    Row(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(
                                enabled = song != null,
                                onClick = viewModel::openSongInfo
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 作者
                        Text(
                            modifier = Modifier.padding(all = 4.dp).alpha(0.8f),
                            text = song?.let { noteWeaverAuthor(it) } ?: stringResource(R.string.note_weaver_select_song_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (song != null) {
                            Icon(
                                painter = painterResource(R.drawable.ic_arrow_right_rounded),
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.constrainAs(controls) {
                bottom.linkTo(parent.bottom, margin = 12.dp)
                start.linkTo(parent.start, margin = 12.dp)
                end.linkTo(parent.end, margin = 12.dp)
            },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PlaybackProgress(
                songTicks = song?.lengthTicks ?: 0,
                song = song,
                playback = playback,
                selectedPath = selectedFile?.toString(),
                onSeek = viewModel.controller::seekTick
            )

            PlaybackControls(
                viewModel = viewModel,
                playState = playback.playState,
                hasSong = song != null,
                hasLibrary = library.isNotEmpty()
            )
        }

        error?.let {
            ErrorBanner(
                modifier = Modifier
                    .fillMaxWidth()
                    .constrainAs(errorRef) {
                        top.linkTo(anchor = parent.top, margin = 12.dp)
                    },
                error = it,
                onDismiss = viewModel::clearError
            )
        }
    }
}

@Composable
private fun ErrorBanner(
    error: NbsPlayerError,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fileName: String
    val reason: String
    when (error) {
        is NbsPlayerError.ParseFailed -> {
            fileName = error.fileName
            reason = error.reason
        }
        is NbsPlayerError.RefreshFailed -> {
            fileName = error.directory.name
            reason = error.reason
        }
        is NbsPlayerError.LoadFailed -> {
            fileName = error.fileName
            reason = error.reason
        }
    }

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Row(
            modifier = Modifier.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = null
                )
            }

            Column(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .weight(1f)
            ) {
                Text(
                    text = stringResource(R.string.note_weaver_load_failed, fileName),
                    style = MaterialTheme.typography.bodyMedium
                )
                if (reason.isNotBlank()) {
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaybackProgress(
    songTicks: Int,
    song: NbsSong?,
    playback: NbsPlaybackState,
    selectedPath: String?,
    onSeek: (Int) -> Unit
) {
    // 拖动预览
    var dragTick by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(selectedPath) { dragTick = null }

    // 总tick数
    val totalTicks = songTicks.coerceAtLeast(0)
    // 当前已播放（拖动预览）的tick数
    val currentTick = (dragTick ?: playback.currentTick).coerceIn(0, totalTicks)
    val enabled = song != null && totalTicks > 0

    Column {
        WavyMusicSlider(
            modifier = Modifier.fillMaxWidth(),
            value = currentTick.toFloat(),
            onValueChange = { dragTick = it.roundToInt().coerceIn(0, totalTicks) },
            onValueChangeFinished = {
                dragTick?.let(onSeek)
                dragTick = null
            },
            enabled = enabled,
            valueRange = 0f..totalTicks.coerceAtLeast(1).toFloat(),
            isPlaying = playback.playState == NbsPlayState.PLAYING,
            waveAmplitudeWhenPlaying = 2.dp,
            waveLength = 40.dp,
        )

        Row(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .fillMaxWidth()
        ) {
            Text(
                text = if (song != null) nbsTickTime(song, currentTick) else "00:00:00",
                style = MaterialTheme.typography.labelMedium
            )

            Spacer(Modifier.weight(1f))

            Text(
                text = if (song != null) nbsTickTime(song, totalTicks) else "00:00:00",
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun PlaybackControls(
    viewModel: NoteWeaverViewModel,
    playState: NbsPlayState,
    hasSong: Boolean,
    hasLibrary: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        val mode = viewModel.playbackMode
        IconButton(onClick = viewModel::cyclePlaybackMode) {
            Icon(
                painter = painterResource(
                    when (mode) {
                        NoteWeaverPlaybackMode.SEQUENTIAL -> R.drawable.ic_repeat
                        NoteWeaverPlaybackMode.SHUFFLE -> R.drawable.ic_shuffle
                        NoteWeaverPlaybackMode.REPEAT_ONE -> R.drawable.ic_repeat_one
                        NoteWeaverPlaybackMode.SONG_LOOP -> R.drawable.ic_autorenew
                    }
                ),
                contentDescription = stringResource(
                    when (mode) {
                        NoteWeaverPlaybackMode.SEQUENTIAL -> R.string.note_weaver_mode_sequential
                        NoteWeaverPlaybackMode.SHUFFLE -> R.string.note_weaver_mode_shuffle
                        NoteWeaverPlaybackMode.REPEAT_ONE -> R.string.note_weaver_mode_repeat_one
                        NoteWeaverPlaybackMode.SONG_LOOP -> R.string.note_weaver_mode_song_loop
                    }
                )
            )
        }

        IconButton(
            onClick = viewModel::previousSong,
            enabled = hasLibrary
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_previous_filled),
                contentDescription = stringResource(R.string.note_weaver_previous)
            )
        }

        FilledIconButton(
            modifier = Modifier.size(52.dp),
            onClick = viewModel::playPause,
            enabled = hasSong || hasLibrary
        ) {
            Icon(
                painter = painterResource(
                    if (playState == NbsPlayState.PLAYING) R.drawable.ic_pause_filled
                    else R.drawable.ic_play_arrow_filled
                ),
                contentDescription = stringResource(
                    if (playState == NbsPlayState.PLAYING) R.string.note_weaver_pause
                    else R.string.note_weaver_play
                )
            )
        }

        IconButton(
            onClick = viewModel::nextSong,
            enabled = hasLibrary
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_skip_next_filled),
                contentDescription = stringResource(R.string.note_weaver_next)
            )
        }

        // 主音量
        VolumeControl(viewModel)
    }
}

@Composable
private fun VolumeControl(viewModel: NoteWeaverViewModel) {
    var expanded by remember { mutableStateOf(false) }
    fun dismiss() {
        viewModel.saveVolume()
        expanded = false
    }

    Box {
        IconButton(onClick = { expanded = !expanded }) {
            Icon(
                painter = painterResource(R.drawable.ic_volume_down),
                contentDescription = stringResource(R.string.note_weaver_master_volume)
            )
        }
        if (expanded) {
            Popup(
                alignment = Alignment.BottomCenter,
                offset = IntOffset(0, -12),
                onDismissRequest = ::dismiss,
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp
                ) {
                    VerticalSlider(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        title = stringResource(R.string.note_weaver_master_volume),
                        value = viewModel.volume,
                        valueRange = 0f..1f,
                        valueText = "${(viewModel.volume * 100).roundToInt()}%",
                        enabled = true,
                        onValueChange = viewModel::updateVolume,
                        onValueChangeFinished = viewModel::saveVolume
                    )
                }
            }
        }
    }
}
