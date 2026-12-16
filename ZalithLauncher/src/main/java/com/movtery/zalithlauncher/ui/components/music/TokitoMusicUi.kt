/*
 * Tokito Launcher
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com>, the Tokito Launcher creators and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.components.music

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.SolidColor
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import com.movtery.zalithlauncher.ui.theme.PlagCorners
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.movtery.zalithlauncher.ui.components.NeonSlider as Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import com.movtery.zalithlauncher.ui.components.NeonSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import com.movtery.zalithlauncher.ui.theme.LocalPlagClock
import com.movtery.zalithlauncher.ui.theme.pingPong
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.ui.components.pixel.PixelAwareDialog as Dialog
import androidx.compose.ui.window.DialogProperties
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.music.MusicCategory
import com.movtery.zalithlauncher.tokito.music.MusicRepeat
import com.movtery.zalithlauncher.tokito.music.MusicTrack
import com.movtery.zalithlauncher.tokito.music.TokitoMusic
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Tokito Launcher: the music tab. The look follows the music apps: the shelves on top (chips), the list of songs with
 * a cover each, and the "now playing" card with the progress, the buttons and the volume.
 *
 * @param inGame shows the options that only make sense inside the game (keep playing when the menu closes)
 */
@Composable
fun TokitoMusicPanel(
    modifier: Modifier = Modifier,
    inGame: Boolean = true
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        if (maxWidth >= 560.dp) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Library(modifier = Modifier.weight(1.2f).fillMaxHeight(), inGame = inGame)
                NowPlaying(modifier = Modifier.weight(1f).fillMaxHeight(), inGame = inGame)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NowPlaying(modifier = Modifier.fillMaxWidth(), inGame = inGame)
                Library(modifier = Modifier.weight(1f).fillMaxWidth(), inGame = inGame)
            }
        }
    }
}

/** The launcher shows the same music tab in a window */
@Composable
fun TokitoMusicDialog(onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 860.dp)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(PlagCorners.of(28.dp)),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 10.dp, top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        modifier = Modifier.size(22.dp),
                        painter = painterResource(R.drawable.ic_tk_queue_music),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                        text = stringResource(R.string.music_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                    Icon(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onDismiss)
                            .padding(8.dp)
                            .size(22.dp),
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = null
                    )
                }
                TokitoMusicPanel(modifier = Modifier.weight(1f), inGame = false)
            }
        }
    }
}

/** The name of a song: the original ones have a text of the app, the ones of the phone or imported have their own */
@Composable
fun trackTitleText(track: MusicTrack): String = track.name ?: stringResource(track.title)

/** The second line of a song: the category and the speed of the original ones, the artist of the others */
@Composable
fun trackSubtitleText(track: MusicTrack): String =
    if (track.uri == null) {
        stringResource(track.category.nameRes) + " · " + track.bpm + " BPM"
    } else {
        track.artist.ifBlank { stringResource(track.category.nameRes) }
    }

/** The permissions that let the launcher read the songs and the MP4 files of the phone (Android 13 split them from the storage) */
internal fun audioPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

/** The launcher can read the media of the phone now (one of the permissions is enough to find something) */
internal fun hasAudioAccess(context: Context): Boolean =
    audioPermissions().any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED } ||
        (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager())

/** What is playing, in a small pill (the header of the game menu): tap to open the music tab */
@Composable
fun MiniPlayerChip(
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val track = TokitoMusic.current ?: return
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(cs.surfaceVariant.copy(alpha = 0.6f))
            .clickable(onClick = onOpen)
            .padding(start = 3.dp, end = 8.dp, top = 3.dp, bottom = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        TrackCover(track = track, modifier = Modifier.size(22.dp), badgeSize = 7.sp, corner = 11.dp)
        Text(
            modifier = Modifier.widthIn(max = 120.dp),
            text = trackTitleText(track),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(
            modifier = Modifier
                .size(18.dp)
                .clickable { TokitoMusic.toggle(context) },
            painter = painterResource(if (TokitoMusic.playing) R.drawable.ic_tk_pause else R.drawable.ic_tk_play),
            contentDescription = null,
            tint = cs.primary
        )
    }
}

/** The cover of a song: a gradient with its own colors and the streak number */
@Composable
fun TrackCover(
    track: MusicTrack,
    modifier: Modifier = Modifier,
    badgeSize: TextUnit = 11.sp,
    corner: Dp = 8.dp
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(track.colorA, track.colorB))),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            modifier = Modifier.fillMaxSize(0.52f),
            painter = painterResource(R.drawable.ic_tk_music_note),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.42f)
        )
        if (track.badge.isNotEmpty()) {
            Text(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 4.dp, bottom = 1.dp),
                text = track.badge,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = badgeSize,
                maxLines = 1
            )
        }
    }
}

/** Three bars that dance while the song plays (faster in the intense songs) */
@Composable
private fun EqualizerBars(
    active: Boolean,
    color: Color,
    level: Int,
    modifier: Modifier = Modifier
) {
    //the slow clock (a few ticks a second) moves the bars; they are scaled from the bottom while drawing (nothing is composed again)
    val clock = LocalPlagClock.current
    val base = 1500 - level.coerceIn(1, 5) * 160
    val periods = intArrayOf(base, base + 240, base - 120)
    val lows = floatArrayOf(0.25f, 0.4f, 0.2f)
    val highs = floatArrayOf(1f, 0.9f, 0.8f)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        for (bar in 0..2) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleY = if (active) {
                            lows[bar] + (highs[bar] - lows[bar]) * clock.pingPong(periods[bar])
                        } else {
                            0.3f
                        }
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .background(color, RoundedCornerShape(1.dp))
            )
        }
    }
}

@Composable
private fun CategoryChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) cs.primary else cs.surfaceVariant.copy(alpha = 0.55f),
        label = "chipBg"
    )
    val fg by animateColorAsState(
        if (selected) cs.onPrimary else cs.onSurfaceVariant,
        label = "chipFg"
    )
    Text(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = fg,
        maxLines = 1
    )
}

/** The shelves, the search box and the list of songs */
@Composable
private fun Library(modifier: Modifier = Modifier, inGame: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by remember { mutableStateOf<MusicCategory?>(null) }
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    val scanning = TokitoMusic.scanning
    //read here, so the list is made again when a song is imported, taken out or found
    val imported = TokitoMusic.importedTracks
    val onDevice = TokitoMusic.deviceTracks
    val currentId = TokitoMusic.current?.id
    val playing = TokitoMusic.playing
    val shown = remember(category, query, imported, onDevice) {
        val needle = query.trim().lowercase()
        TokitoMusic.byCategory(category).filter { track ->
            needle.isEmpty() ||
                (track.name ?: context.getString(track.title)).lowercase().contains(needle) ||
                track.artist.lowercase().contains(needle)
        }
    }

    fun scan() {
        scope.launch {
            val count = TokitoMusic.scanDevice(context)
            category = MusicCategory.DEVICE
            note = if (count == 0) {
                context.getString(R.string.music_none_found)
            } else {
                context.getString(R.string.music_found_label) + ": " + count
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) scan() else note = context.getString(R.string.music_permission_denied)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val added = TokitoMusic.importSongs(context, uris)
                category = MusicCategory.IMPORTED
                note = context.getString(R.string.music_imported_label) + ": " + added
            }
        }
    }

    LaunchedEffect(Unit) {
        TokitoMusic.loadImported()
        //when the phone already allowed it, the songs are found without asking again
        if (hasAudioAccess(context) && TokitoMusic.deviceTracks.isEmpty() && !TokitoMusic.scanning) {
            TokitoMusic.scanDevice(context)
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SearchBox(
            modifier = Modifier.fillMaxWidth(),
            value = query,
            onValueChange = { query = it }
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                CategoryChip(stringResource(R.string.music_cat_all), category == null) { category = null }
            }
            items(MusicCategory.entries) { entry ->
                CategoryChip(stringResource(entry.nameRes), category == entry) { category = entry }
            }
        }
        if (!inGame) {
            //opening the file picker or the permission window inside the game would pause it, so only the launcher has these
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                //the first button finds every song and MP4 of the whole phone, the second one picks files by hand
                ActionChip(
                    text = stringResource(if (scanning) R.string.music_scanning else R.string.music_scan),
                    enabled = !scanning,
                    onClick = {
                        if (hasAudioAccess(context)) scan() else permissionLauncher.launch(audioPermissions())
                    }
                )
                ActionChip(
                    text = stringResource(R.string.music_import),
                    enabled = true,
                    onClick = { importLauncher.launch(arrayOf("audio/*", "video/mp4")) }
                )
            }
        }
        Text(
            text = stringResource(category?.descRes ?: R.string.music_cat_all_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val message = note
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (shown.isEmpty()) {
            if (query.isNotBlank()) {
                Text(
                    text = stringResource(R.string.music_no_results),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (category == MusicCategory.DEVICE && !scanning) {
                Text(
                    text = stringResource(R.string.music_none_found),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            itemsIndexed(shown, key = { _, track -> track.id }) { _, track ->
                TrackRow(
                    track = track,
                    isCurrent = currentId == track.id,
                    isPlaying = playing,
                    removable = track.category == MusicCategory.IMPORTED,
                    onRemove = { TokitoMusic.removeImported(track) },
                    onClick = {
                        if (currentId == track.id) TokitoMusic.toggle(context)
                        else TokitoMusic.play(context, track, shown)
                    }
                )
            }
        }
    }
}

/** The search box: a pill with a magnifier, the hint and a little cross that clears it */
@Composable
private fun SearchBox(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = cs.onSurface),
        cursorBrush = SolidColor(cs.primary),
        decorationBox = { inner ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(cs.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    modifier = Modifier.size(16.dp),
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = cs.onSurfaceVariant
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = stringResource(R.string.music_search_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    Icon(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .clickable { onValueChange("") },
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = null,
                        tint = cs.onSurfaceVariant
                    )
                }
            }
        }
    )
}

/** A button with a line around it (the chips of the shelves are filled, these start an action) */
@Composable
private fun ActionChip(text: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(
        modifier = Modifier
            .clip(CircleShape)
            .border(1.dp, cs.primary.copy(alpha = if (enabled) 0.7f else 0.3f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (enabled) cs.primary else cs.onSurfaceVariant,
        maxLines = 1
    )
}

@Composable
private fun TrackRow(
    track: MusicTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    removable: Boolean,
    onRemove: () -> Unit,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (isCurrent) cs.primary.copy(alpha = 0.14f) else Color.Transparent,
        label = "trackBg"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PlagCorners.of(12.dp)))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TrackCover(track = track, modifier = Modifier.size(42.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = trackTitleText(track),
                style = MaterialTheme.typography.titleSmall,
                color = if (isCurrent) cs.primary else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = trackSubtitleText(track),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isCurrent) {
            EqualizerBars(
                modifier = Modifier.size(width = 18.dp, height = 16.dp),
                active = isPlaying,
                color = cs.primary,
                level = track.level
            )
        } else {
            Icon(
                modifier = Modifier.size(18.dp),
                painter = painterResource(R.drawable.ic_tk_play),
                contentDescription = null,
                tint = cs.onSurfaceVariant.copy(alpha = 0.6f)
            )
        }
        if (removable) {
            Icon(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove)
                    .padding(6.dp),
                painter = painterResource(R.drawable.ic_close),
                contentDescription = null,
                tint = cs.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }
    }
}

/** The card of the song that is playing: cover, progress, buttons, volume */
@Composable
private fun NowPlaying(
    modifier: Modifier = Modifier,
    inGame: Boolean
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val track = TokitoMusic.current
    val colorA = track?.colorA ?: cs.primary
    val colorB = track?.colorB ?: cs.tertiary

    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(track?.id, TokitoMusic.playing) {
        while (isActive) {
            if (!dragging) position = TokitoMusic.positionMs()
            delay(250L)
        }
    }
    val duration = TokitoMusic.durationMs
    val fraction = when {
        dragging -> dragFraction
        duration > 0L -> (position.toFloat() / duration).coerceIn(0f, 1f)
        else -> 0f
    }
    var volume by remember { mutableFloatStateOf(AllSettings.menuMusicVolume.getValue().toFloat()) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(PlagCorners.of(20.dp)))
            .background(
                Brush.verticalGradient(
                    listOf(
                        colorA.copy(alpha = 0.5f),
                        colorB.copy(alpha = 0.22f),
                        Color.Transparent
                    )
                )
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (track != null) {
                TrackCover(track = track, modifier = Modifier.size(64.dp), badgeSize = 16.sp, corner = 12.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(PlagCorners.of(12.dp)))
                        .background(cs.surfaceVariant.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        modifier = Modifier.size(30.dp),
                        painter = painterResource(R.drawable.ic_tk_music_note),
                        contentDescription = null,
                        tint = cs.onSurfaceVariant
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.music_now_playing),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.primary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (track != null) trackTitleText(track) else stringResource(R.string.music_nothing),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (track != null) {
                        trackSubtitleText(track)
                    } else {
                        stringResource(R.string.music_pick_one)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Slider(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
            value = fraction,
            onValueChange = {
                dragging = true
                dragFraction = it
            },
            onValueChangeFinished = {
                TokitoMusic.seekTo(dragFraction)
                position = (duration * dragFraction).toLong()
                dragging = false
            },
            enabled = track != null && duration > 0L,
            colors = SliderDefaults.colors(
                thumbColor = cs.primary,
                activeTrackColor = cs.primary,
                inactiveTrackColor = cs.onSurface.copy(alpha = 0.18f)
            )
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = formatTime(if (dragging) (duration * dragFraction).toLong() else position),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = formatTime(duration),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ControlIcon(R.drawable.ic_tk_shuffle, active = TokitoMusic.shuffle) { TokitoMusic.toggleShuffle() }
            ControlIcon(R.drawable.ic_tk_skip_previous, size = 28.dp) { TokitoMusic.previous(context) }
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(cs.primary)
                    .clickable { TokitoMusic.toggle(context) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    modifier = Modifier.size(30.dp),
                    painter = painterResource(
                        if (TokitoMusic.playing || TokitoMusic.preparing) R.drawable.ic_tk_pause else R.drawable.ic_tk_play
                    ),
                    contentDescription = null,
                    tint = cs.onPrimary
                )
            }
            ControlIcon(R.drawable.ic_tk_skip_next, size = 28.dp) { TokitoMusic.next(context) }
            ControlIcon(
                if (TokitoMusic.repeat == MusicRepeat.ONE) R.drawable.ic_tk_repeat_one else R.drawable.ic_tk_repeat,
                active = TokitoMusic.repeat != MusicRepeat.OFF
            ) { TokitoMusic.cycleRepeat() }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                modifier = Modifier.size(16.dp),
                painter = painterResource(R.drawable.ic_tk_volume_mute),
                contentDescription = null,
                tint = cs.onSurfaceVariant
            )
            Slider(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp),
                value = volume,
                valueRange = 0f..100f,
                onValueChange = {
                    volume = it
                    AllSettings.menuMusicVolume.updateState(it.toInt())
                    TokitoMusic.applyVolume(it.toInt())
                },
                onValueChangeFinished = { AllSettings.menuMusicVolume.save(volume.toInt()) },
                colors = SliderDefaults.colors(
                    thumbColor = cs.onSurface,
                    activeTrackColor = cs.onSurface.copy(alpha = 0.85f),
                    inactiveTrackColor = cs.onSurface.copy(alpha = 0.18f)
                )
            )
            Icon(
                modifier = Modifier.size(16.dp),
                painter = painterResource(R.drawable.ic_tk_volume_up),
                contentDescription = null,
                tint = cs.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.music_island_show),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
            Switch(
                modifier = Modifier.scale(0.75f),
                checked = AllSettings.musicIslandEnabled.state,
                onCheckedChange = { AllSettings.musicIslandEnabled.save(it) }
            )
        }

        if (inGame) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = stringResource(R.string.music_keep_playing),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                Switch(
                    modifier = Modifier.scale(0.75f),
                    checked = AllSettings.menuMusicKeepPlaying.state,
                    onCheckedChange = { AllSettings.menuMusicKeepPlaying.save(it) }
                )
            }
        }
    }
}

@Composable
private fun ControlIcon(
    iconRes: Int,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    active: Boolean = false,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Icon(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(8.dp)
            .size(size),
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = if (active) cs.primary else cs.onSurface.copy(alpha = 0.85f)
    )
}

/** The time of a song as m:ss */
internal fun formatTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(total / 60L, total % 60L)
}
