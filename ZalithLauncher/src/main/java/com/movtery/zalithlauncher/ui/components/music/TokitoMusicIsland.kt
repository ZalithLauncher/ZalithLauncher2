/*
 * Plag Launcher - unofficial modified version of Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors (Zalith Launcher 2)
 * Modifications Copyright (C) 2026 Plag Launcher contributors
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

package com.movtery.zalithlauncher.ui.components.music

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.music.Lyrics
import com.movtery.zalithlauncher.tokito.music.MusicRepeat
import com.movtery.zalithlauncher.tokito.music.MusicTrack
import com.movtery.zalithlauncher.tokito.music.TokitoLyrics
import com.movtery.zalithlauncher.tokito.music.TokitoMusic
import com.movtery.zalithlauncher.tokito.music.TokitoMusicFx
import com.movtery.zalithlauncher.tokito.music.eqPresets
import com.movtery.zalithlauncher.ui.components.NeonSlider
import com.movtery.zalithlauncher.ui.components.NeonSwitch
import com.movtery.zalithlauncher.ui.components.pixel.NeonButton
import com.movtery.zalithlauncher.ui.components.pixel.NeonDivider
import com.movtery.zalithlauncher.ui.components.pixel.NeonText
import com.movtery.zalithlauncher.ui.components.pixel.NeonTextSize
import com.movtery.zalithlauncher.ui.components.pixel.PixelColors
import com.movtery.zalithlauncher.ui.components.pixel.PixelState
import com.movtery.zalithlauncher.ui.components.pixel.PixelTheme
import com.movtery.zalithlauncher.ui.components.pixel.PixelTones
import com.movtery.zalithlauncher.ui.theme.NeonLights
import com.movtery.zalithlauncher.ui.theme.PlagCorners
import com.movtery.zalithlauncher.ui.theme.neonGlass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** What the island shows while it is a pill */
private const val MODE_RHYTHM = 0
private const val MODE_LYRICS = 1
private const val MODE_TITLE = 2

private val PillHeight = 40.dp
private val CardWidth = 316.dp

/**
 * Plag Launcher: the "island" of the music. A small pill of neon glass that floats at the top of the screen while a song is
 * loaded. It can show the rhythm of the song (bars, a wave or dots), the line of the lyrics that is being sung (when the
 * player added the LRC file of the song) or just the title. A tap opens it as a card with the buttons (previous, play,
 * next, shuffle, repeat), the volume, the equalizer and the settings of the island. A tap outside closes it again.
 *
 * Put it as the last child of a box that covers the screen, so it floats over the rest.
 *
 * @param inGame inside the game the options that open another window (the file picker, the permission) are not offered,
 * because that would pause the game
 */
@Composable
fun TokitoMusicIsland(
    modifier: Modifier = Modifier,
    topPadding: Dp = 6.dp,
    inGame: Boolean = false
) {
    val track = TokitoMusic.current
    val visible = AllSettings.musicIslandEnabled.state && track != null
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (!visible) expanded = false
    }

    if (visible && track != null) {
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val room = (maxHeight - topPadding - 10.dp).coerceAtLeast(160.dp)
            if (expanded) {
                //a tap outside of the card closes it
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { expanded = false }
                )
            }
            //the island is dark neon glass in every theme of the launcher
            PixelTheme {
                IslandBody(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topPadding),
                    track = track,
                    expanded = expanded,
                    maxCardHeight = room,
                    inGame = inGame,
                    onToggle = { expanded = !expanded }
                )
            }
        }
    }
}

@Composable
private fun IslandBody(
    track: MusicTrack,
    expanded: Boolean,
    maxCardHeight: Dp,
    inGame: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = PixelState.palette
    val lights = remember(palette.accent, palette.second) { NeonLights(main = palette.accent, second = palette.second) }
    val mode = AllSettings.musicIslandMode.state.coerceIn(0, 2)
    val pillWidth = when (mode) {
        MODE_RHYTHM -> 176.dp
        MODE_LYRICS -> 232.dp
        else -> 204.dp
    }
    val width by animateDpAsState(
        targetValue = if (expanded) CardWidth else pillWidth,
        animationSpec = tween(durationMillis = 220),
        label = "island-width"
    )
    var tab by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .padding(8.dp)
            .width(width)
            .neonGlass(
                shape = RoundedCornerShape(PlagCorners.of(if (expanded) 24.dp else 22.dp)),
                lights = lights,
                glow = 6.dp,
                line = 1.5.dp,
                fillAlpha = 0.94f,
                flares = expanded,
                ink = PixelColors.Night,
                solid = true
            )
            .animateContentSize(animationSpec = tween(durationMillis = 220))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            IslandHeader(track = track, mode = mode, expanded = expanded, onToggle = onToggle)
            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeonDivider()
                    Row(modifier = Modifier.fillMaxWidth()) {
                        IslandTab(stringResource(R.string.music_island_tab_playing), tab == 0) { tab = 0 }
                        IslandTab(stringResource(R.string.music_island_tab_eq), tab == 1) { tab = 1 }
                        IslandTab(stringResource(R.string.music_island_tab_island), tab == 2) { tab = 2 }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = (maxCardHeight - PillHeight - 76.dp).coerceAtLeast(100.dp))
                            .verticalScroll(rememberScrollState())
                    ) {
                        when (tab) {
                            0 -> PlayingTab(track)
                            1 -> EqualizerTab()
                            else -> IslandSettingsTab(track = track, inGame = inGame)
                        }
                    }
                }
            }
        }
    }
}

/** The top of the island: the cover, what the pill shows and the play button. A tap on it opens or closes the card. */
@Composable
private fun IslandHeader(
    track: MusicTrack,
    mode: Int,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(PillHeight)
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TrackCover(track = track, modifier = Modifier.size(26.dp), badgeSize = 7.sp, corner = 8.dp)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(26.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (expanded || mode == MODE_TITLE) {
                val artist = if (expanded) "" else track.artist
                NeonText(
                    text = if (artist.isBlank()) trackTitleText(track) else trackTitleText(track) + " · " + artist,
                    color = PixelColors.Text,
                    size = NeonTextSize.SMALL
                )
            } else if (mode == MODE_RHYTHM) {
                IslandRhythm(track = track, modifier = Modifier.fillMaxSize())
            } else {
                IslandLyric(track = track)
            }
        }
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .clickable { TokitoMusic.toggle(context) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                modifier = Modifier.size(18.dp),
                painter = painterResource(
                    if (TokitoMusic.playing || TokitoMusic.preparing) R.drawable.ic_tk_pause else R.drawable.ic_tk_play
                ),
                contentDescription = null,
                tint = PixelColors.Text
            )
        }
    }
}

// ------------------------------------------------------------------------------------------------------------ rhythm

/**
 * The rhythm of the song. The levels come from the real sound when the phone lets the launcher read it (it needs the
 * permission to record audio, but it only listens to the audio of the own player, nothing is recorded); if not, the
 * movement is made up from the BPM of the song. It draws about 30 times per second, only while the song plays.
 */
@Composable
private fun IslandRhythm(track: MusicTrack, modifier: Modifier = Modifier) {
    val style = AllSettings.musicIslandStyle.state.coerceIn(0, 2)
    val playing = TokitoMusic.playing
    val levels = remember { FloatArray(TokitoMusicFx.BANDS) }
    val tick = remember { mutableIntStateOf(0) }
    val palette = PixelState.palette
    val main = palette.accent
    val second = palette.second

    DisposableEffect(Unit) {
        TokitoMusicFx.setVisualizer(true)
        onDispose { TokitoMusicFx.setVisualizer(false) }
    }
    LaunchedEffect(playing, track.id) {
        val begin = System.nanoTime()
        while (isActive) {
            if (playing) {
                if (TokitoMusicFx.realSound) {
                    TokitoMusicFx.levels.copyInto(levels)
                } else {
                    TokitoMusicFx.simulate((System.nanoTime() - begin) / 1_000_000_000f, track.bpm, track.level, levels)
                }
            } else {
                //paused: the bars fall down and stop
                for (index in levels.indices) levels[index] = levels[index] * 0.85f
            }
            tick.intValue += 1
            if (!playing && levels.all { it < 0.03f }) break
            delay(33L)
        }
    }
    Canvas(modifier = modifier) {
        drawRhythm(frame = tick.intValue, style = style, levels = levels, main = main, second = second)
    }
}

@Suppress("UNUSED_PARAMETER")
private fun DrawScope.drawRhythm(frame: Int, style: Int, levels: FloatArray, main: Color, second: Color) {
    val count = levels.size
    val width = size.width
    val height = size.height
    val brush = Brush.horizontalGradient(colors = listOf(main, second), startX = 0f, endX = width)
    when (style) {
        0 -> {
            //bars
            val gap = 3.dp.toPx()
            val bar = ((width - gap * (count - 1)) / count).coerceAtLeast(1f)
            for (index in 0 until count) {
                val level = levels[index].coerceIn(0f, 1f)
                val barHeight = (height * (0.12f + 0.88f * level)).coerceAtLeast(2.dp.toPx())
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(index * (bar + gap), (height - barHeight) / 2f),
                    size = Size(bar, barHeight),
                    cornerRadius = CornerRadius(bar / 2f)
                )
            }
        }

        1 -> {
            //a wave: smooth curves from one band to the next, up on the even bands and down on the odd ones
            val middle = height / 2f
            val amplitude = height * 0.42f
            val path = Path()
            var previousX = 0f
            var previousY = middle
            for (index in 0 until count) {
                val x = if (count > 1) width * index / (count - 1f) else 0f
                val side = if (index % 2 == 0) 1f else -1f
                val y = middle - side * levels[index].coerceIn(0f, 1f) * amplitude
                if (index == 0) {
                    path.moveTo(x, y)
                } else {
                    val halfWay = (previousX + x) / 2f
                    path.cubicTo(halfWay, previousY, halfWay, y, x, y)
                }
                previousX = x
                previousY = y
            }
            drawPath(
                path = path,
                brush = brush,
                alpha = 0.30f,
                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = path,
                brush = brush,
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        else -> {
            //dots
            val step = width / count
            for (index in 0 until count) {
                val level = levels[index].coerceIn(0f, 1f)
                val shade = lerp(main, second, if (count > 1) index / (count - 1f) else 0f)
                drawCircle(
                    color = shade.copy(alpha = 0.55f + 0.45f * level),
                    radius = 1.6.dp.toPx() + level * 3.2.dp.toPx(),
                    center = Offset(step * (index + 0.5f), height / 2f)
                )
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------------------ lyrics

/** The line of the lyrics that is being sung (the lyrics are the LRC file that the player added for the song) */
@Composable
private fun IslandLyric(track: MusicTrack, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var lyrics by remember(track.id) { mutableStateOf<Lyrics?>(null) }
    var line by remember(track.id) { mutableStateOf("") }
    val version = TokitoLyrics.version
    LaunchedEffect(track.id, version) {
        lyrics = withContext(Dispatchers.IO) { TokitoLyrics.get(context, track) }
    }
    val current = lyrics
    LaunchedEffect(current) {
        if (current != null) {
            while (isActive) {
                val index = current.indexAt(TokitoMusic.positionMs())
                line = if (index >= 0) current.lines[index].text else ""
                delay(200L)
            }
        }
    }
    if (current == null) {
        NeonText(
            modifier = modifier,
            text = stringResource(R.string.music_island_no_lyrics),
            color = PixelColors.TextDim,
            size = NeonTextSize.SMALL
        )
    } else {
        Crossfade(targetState = line, label = "island-lyric") { text ->
            NeonText(
                modifier = modifier,
                text = text.ifBlank { "♪" },
                color = PixelColors.Text,
                size = NeonTextSize.SMALL
            )
        }
    }
}

// ------------------------------------------------------------------------------------------------------------ the card

@Composable
private fun RowScope.IslandTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        NeonText(
            text = text,
            color = if (selected) PixelColors.Text else PixelColors.TextDim,
            size = NeonTextSize.SMALL,
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .padding(top = 3.dp)
                .width(28.dp)
                .height(2.dp)
                .background(if (selected) PixelColors.Pink else Color.Transparent, RoundedCornerShape(1.dp))
        )
    }
}

@Composable
private fun IslandIcon(
    iconRes: Int,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Icon(
        modifier = modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(8.dp)
            .size(size),
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = if (active) PixelColors.Pink else PixelColors.Text.copy(alpha = 0.9f)
    )
}

/** Cover, title, progress, buttons and volume */
@Composable
private fun PlayingTab(track: MusicTrack) {
    val context = LocalContext.current
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(track.id, TokitoMusic.playing) {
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

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TrackCover(track = track, modifier = Modifier.size(54.dp), badgeSize = 14.sp, corner = 12.dp)
            Column(modifier = Modifier.weight(1f)) {
                NeonText(
                    text = trackTitleText(track),
                    color = PixelColors.Text,
                    size = NeonTextSize.NORMAL,
                    maxLines = 2
                )
                NeonText(
                    text = trackSubtitleText(track),
                    color = PixelColors.TextDim,
                    size = NeonTextSize.SMALL
                )
            }
        }
        NeonSlider(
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
            enabled = duration > 0L
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            NeonText(
                text = formatTime(if (dragging) (duration * dragFraction).toLong() else position),
                color = PixelColors.TextDim,
                size = NeonTextSize.MICRO
            )
            Spacer(modifier = Modifier.weight(1f))
            NeonText(
                text = formatTime(duration),
                color = PixelColors.TextDim,
                size = NeonTextSize.MICRO
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IslandIcon(R.drawable.ic_tk_shuffle, active = TokitoMusic.shuffle) { TokitoMusic.toggleShuffle() }
            IslandIcon(R.drawable.ic_tk_skip_previous, size = 26.dp) { TokitoMusic.previous(context) }
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(PixelColors.Pink)
                    .clickable { TokitoMusic.toggle(context) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    modifier = Modifier.size(28.dp),
                    painter = painterResource(
                        if (TokitoMusic.playing || TokitoMusic.preparing) R.drawable.ic_tk_pause else R.drawable.ic_tk_play
                    ),
                    contentDescription = null,
                    tint = PixelColors.OnPink
                )
            }
            IslandIcon(R.drawable.ic_tk_skip_next, size = 26.dp) { TokitoMusic.next(context) }
            IslandIcon(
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
                tint = PixelColors.TextDim
            )
            NeonSlider(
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
                onValueChangeFinished = { AllSettings.menuMusicVolume.save(volume.toInt()) }
            )
            Icon(
                modifier = Modifier.size(16.dp),
                painter = painterResource(R.drawable.ic_tk_volume_up),
                contentDescription = null,
                tint = PixelColors.TextDim
            )
        }
    }
}

private fun frequencyText(hz: Int): String =
    if (hz >= 1000) "%.1f kHz".format(hz / 1000f) else "$hz Hz"

/** The equalizer of the phone: the ready curves and a slider for each band */
@Composable
private fun EqualizerTab() {
    val enabled = AllSettings.musicEqEnabled.state
    val available = TokitoMusicFx.eqAvailable
    val freqs = TokitoMusicFx.eqFreqs
    val percents = TokitoMusicFx.eqPercents
    val preset = AllSettings.musicEqPreset.state

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NeonText(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.music_eq_title),
                color = PixelColors.Text,
                size = NeonTextSize.NORMAL
            )
            NeonSwitch(
                checked = enabled,
                onCheckedChange = { TokitoMusicFx.setEqEnabled(it) },
                enabled = available
            )
        }
        if (!available) {
            NeonText(
                text = stringResource(R.string.music_eq_unavailable),
                color = PixelColors.TextDim,
                size = NeonTextSize.SMALL,
                maxLines = 3
            )
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                eqPresets.forEachIndexed { index, item ->
                    NeonButton(
                        text = stringResource(item.nameRes),
                        onClick = { TokitoMusicFx.setEqPreset(index) },
                        tone = if (preset == index) PixelTones.Pink else PixelTones.Dark,
                        size = NeonTextSize.SMALL,
                        selected = preset == index
                    )
                }
            }
            if (preset < 0) {
                NeonText(
                    text = stringResource(R.string.music_eq_custom),
                    color = PixelColors.TextDim,
                    size = NeonTextSize.MICRO
                )
            }
            percents.forEachIndexed { band, percent ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeonText(
                        modifier = Modifier.width(52.dp),
                        text = frequencyText(freqs.getOrNull(band) ?: 0),
                        color = PixelColors.TextDim,
                        size = NeonTextSize.MICRO
                    )
                    NeonSlider(
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp),
                        value = percent.toFloat(),
                        valueRange = -100f..100f,
                        onValueChange = { TokitoMusicFx.setEqBand(band, it.roundToInt()) },
                        onValueChangeFinished = { TokitoMusicFx.saveEq() },
                        enabled = enabled
                    )
                }
            }
        }
    }
}

/** What the island shows, how the rhythm looks, where its sound comes from and the lyrics of the song */
@Composable
private fun IslandSettingsTab(track: MusicTrack, inGame: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mode = AllSettings.musicIslandMode.state
    val style = AllSettings.musicIslandStyle.state
    val version = TokitoLyrics.version
    var hasLyrics by remember(track.id, version) { mutableStateOf(false) }
    var lyricsNote by remember(track.id) { mutableStateOf<String?>(null) }
    var micAllowed by remember { mutableStateOf(TokitoMusicFx.hasAudioPermission(context)) }
    LaunchedEffect(track.id, version) {
        hasLyrics = withContext(Dispatchers.IO) { TokitoLyrics.get(context, track) != null }
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micAllowed = granted
        if (granted) TokitoMusicFx.setVisualizer(true)
    }
    val lyricsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val ok = TokitoLyrics.import(context, track, uri)
                lyricsNote = context.getString(
                    if (ok) R.string.music_island_lyrics_loaded else R.string.music_island_lyrics_bad
                )
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NeonText(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.music_island_show),
                color = PixelColors.Text,
                size = NeonTextSize.NORMAL
            )
            NeonSwitch(
                checked = AllSettings.musicIslandEnabled.state,
                onCheckedChange = { AllSettings.musicIslandEnabled.save(it) }
            )
        }

        NeonText(
            text = stringResource(R.string.music_island_mode),
            color = PixelColors.TextDim,
            size = NeonTextSize.SMALL
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoiceButton(stringResource(R.string.music_island_mode_rhythm), mode == MODE_RHYTHM) {
                AllSettings.musicIslandMode.save(MODE_RHYTHM)
            }
            ChoiceButton(stringResource(R.string.music_island_mode_lyrics), mode == MODE_LYRICS) {
                AllSettings.musicIslandMode.save(MODE_LYRICS)
            }
            ChoiceButton(stringResource(R.string.music_island_mode_title), mode == MODE_TITLE) {
                AllSettings.musicIslandMode.save(MODE_TITLE)
            }
        }

        if (mode == MODE_RHYTHM) {
            NeonText(
                text = stringResource(R.string.music_island_style),
                color = PixelColors.TextDim,
                size = NeonTextSize.SMALL
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoiceButton(stringResource(R.string.music_island_style_bars), style == 0) {
                    AllSettings.musicIslandStyle.save(0)
                }
                ChoiceButton(stringResource(R.string.music_island_style_wave), style == 1) {
                    AllSettings.musicIslandStyle.save(1)
                }
                ChoiceButton(stringResource(R.string.music_island_style_dots), style == 2) {
                    AllSettings.musicIslandStyle.save(2)
                }
            }
            if (TokitoMusicFx.realSound) {
                NeonText(
                    text = stringResource(R.string.music_island_real_on),
                    color = PixelColors.Green,
                    size = NeonTextSize.SMALL,
                    maxLines = 2
                )
            } else if (!micAllowed) {
                if (inGame) {
                    NeonText(
                        text = stringResource(R.string.music_island_launcher_only),
                        color = PixelColors.TextDim,
                        size = NeonTextSize.SMALL,
                        maxLines = 2
                    )
                } else {
                    NeonButton(
                        text = stringResource(R.string.music_island_real),
                        onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        size = NeonTextSize.SMALL
                    )
                }
                NeonText(
                    text = stringResource(R.string.music_island_real_hint),
                    color = PixelColors.TextDim,
                    size = NeonTextSize.MICRO,
                    maxLines = 5
                )
            }
        }

        if (mode == MODE_LYRICS) {
            NeonText(
                text = stringResource(if (hasLyrics) R.string.music_island_lyrics_loaded else R.string.music_island_no_lyrics),
                color = if (hasLyrics) PixelColors.Green else PixelColors.TextDim,
                size = NeonTextSize.SMALL,
                maxLines = 2
            )
            if (inGame) {
                NeonText(
                    text = stringResource(R.string.music_island_launcher_only),
                    color = PixelColors.TextDim,
                    size = NeonTextSize.SMALL,
                    maxLines = 2
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NeonButton(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.music_island_lyrics_add),
                        onClick = { lyricsLauncher.launch(arrayOf("*/*")) },
                        size = NeonTextSize.SMALL
                    )
                    if (hasLyrics) {
                        NeonButton(
                            modifier = Modifier.weight(1f),
                            text = stringResource(R.string.music_island_lyrics_remove),
                            onClick = { TokitoLyrics.remove(context, track) },
                            tone = PixelTones.Red,
                            size = NeonTextSize.SMALL
                        )
                    }
                }
            }
            NeonText(
                text = stringResource(R.string.music_island_lyrics_hint),
                color = PixelColors.TextDim,
                size = NeonTextSize.MICRO,
                maxLines = 5
            )
            val note = lyricsNote
            if (note != null) {
                NeonText(
                    text = note,
                    color = PixelColors.Yellow,
                    size = NeonTextSize.SMALL,
                    maxLines = 3
                )
            }
        }
    }
}

/** One of a few choices side by side: the chosen one is lit */
@Composable
private fun RowScope.ChoiceButton(text: String, selected: Boolean, onClick: () -> Unit) {
    NeonButton(
        modifier = Modifier.weight(1f),
        text = text,
        onClick = onClick,
        tone = if (selected) PixelTones.Pink else PixelTones.Dark,
        size = NeonTextSize.SMALL,
        selected = selected
    )
}
