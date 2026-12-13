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

package com.movtery.zalithlauncher.tokito.music

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Equalizer
import android.media.audiofx.Visualizer
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

private const val TAG = "TokitoMusicFx"

// ------------------------------------------------------------------------------------------------------------ lyrics

/** One line of a lyrics file: when it starts and what it says */
class LyricLine(val timeMs: Long, val text: String)

/** Lyrics with time stamps (the LRC files) */
class Lyrics(val lines: List<LyricLine>) {
    /** The line that is on at [positionMs] (-1: the song did not reach the first line yet) */
    fun indexAt(positionMs: Long): Int {
        var low = 0
        var high = lines.size - 1
        var found = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (lines[middle].timeMs <= positionMs) {
                found = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return found
    }
}

/**
 * Plag Launcher: the lyrics of the songs. The launcher has no lyrics of its own (the original songs have no words and the
 * lyrics of other songs belong to other people), so the player adds the LRC file of a song (the lines with the time stamps)
 * and the island of the music shows the line that is being sung. The files are kept inside the app, one per song.
 */
object TokitoLyrics {
    /** Changes when a lyrics file is added or removed (the screens read it to refresh) */
    var version by mutableIntStateOf(0)
        private set

    private const val LIMIT = 1_500_000

    /** The lyrics that were read (a song with no lyrics is kept as [NONE], so its file is not looked for again) */
    private val cache = ConcurrentHashMap<String, Lyrics>()
    private val NONE = Lyrics(emptyList())

    private val stamp = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?\]""")
    private val wordStamp = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")

    private fun fileOf(context: Context, track: MusicTrack): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(track.id.toByteArray(Charsets.UTF_8))
        val key = digest.joinToString("") { "%02x".format(it) }.take(24)
        return File(File(context.applicationContext.filesDir, "music_lyrics"), "$key.lrc")
    }

    /** The lyrics of the song, or null when there are none (it reads a small file: call it out of the main thread) */
    fun get(context: Context, track: MusicTrack): Lyrics? {
        val file = fileOf(context, track)
        val known = cache[file.name]
        if (known != null) return if (known === NONE) null else known
        val parsed = if (file.isFile) runCatching { parse(decode(file.readBytes())) }.getOrNull() else null
        cache[file.name] = parsed ?: NONE
        return parsed
    }

    /** The player picked an LRC file for the song. Returns false when the file has no lines with time stamps. */
    suspend fun import(context: Context, track: MusicTrack, uri: Uri): Boolean {
        val app = context.applicationContext
        val ok = withContext(Dispatchers.IO) {
            try {
                val bytes = app.contentResolver.openInputStream(uri)?.use { readLimited(it) }
                    ?: return@withContext false
                val text = decode(bytes)
                val lyrics = parse(text) ?: return@withContext false
                val file = fileOf(app, track)
                file.parentFile?.mkdirs()
                file.writeText(text, Charsets.UTF_8)
                cache[file.name] = lyrics
                true
            } catch (t: Throwable) {
                Logger.warning(TAG, "Could not read the lyrics", t)
                false
            }
        }
        if (ok) version += 1
        return ok
    }

    fun remove(context: Context, track: MusicTrack) {
        val file = fileOf(context, track)
        runCatching { file.delete() }
        cache[file.name] = NONE
        version += 1
    }

    /** Reads at most [LIMIT] bytes (null: the file is too big to be a lyrics file) */
    private fun readLimited(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > LIMIT) return null
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    /** UTF-8, and the old Latin-1 files when the text is not valid UTF-8 */
    private fun decode(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        return if (utf8.contains('�')) String(bytes, Charsets.ISO_8859_1) else utf8
    }

    /** Reads the lines "[mm:ss.xx] text" (more than one time stamp per line and [offset:] are understood). Null: no lines. */
    fun parse(text: String): Lyrics? {
        var offset = 0L
        val lines = ArrayList<LyricLine>()
        for (raw in text.lineSequence()) {
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty()) continue
            if (line.startsWith("[offset:", ignoreCase = true)) {
                offset = line.substringAfter(':').substringBefore(']').trim().toLongOrNull() ?: 0L
                continue
            }
            val times = ArrayList<Long>()
            var position = 0
            while (true) {
                val match = stamp.find(line, position) ?: break
                if (match.range.first != position) break
                val minutes = match.groupValues[1].toLong()
                val seconds = match.groupValues[2].toLong()
                val fraction = match.groupValues[3]
                val millis = if (fraction.isEmpty()) 0L else fraction.padEnd(3, '0').take(3).toLong()
                times.add(minutes * 60_000L + seconds * 1000L + millis)
                position = match.range.last + 1
            }
            if (times.isEmpty()) continue
            val words = line.substring(position).replace(wordStamp, "").trim()
            for (time in times) lines.add(LyricLine(time, words))
        }
        if (lines.size < 2) return null
        lines.sortBy { it.timeMs }
        return Lyrics(lines.map { LyricLine((it.timeMs - offset).coerceAtLeast(0L), it.text) })
    }
}

// ------------------------------------------------------------------------------------------------------ equalizer

/** A curve of the equalizer: five points from the lowest sound to the highest, in percent (-100 to 100) */
class EqPreset(@StringRes val nameRes: Int, val curve: List<Int>)

val eqPresets: List<EqPreset> = listOf(
    EqPreset(R.string.music_eq_preset_flat, listOf(0, 0, 0, 0, 0)),
    EqPreset(R.string.music_eq_preset_bass, listOf(60, 40, 0, -10, -10)),
    EqPreset(R.string.music_eq_preset_treble, listOf(-10, -5, 0, 40, 60)),
    EqPreset(R.string.music_eq_preset_vocal, listOf(-20, 0, 35, 25, -5)),
    EqPreset(R.string.music_eq_preset_rock, listOf(45, 25, -15, 25, 45)),
    EqPreset(R.string.music_eq_preset_pop, listOf(-10, 25, 40, 25, -10)),
    EqPreset(R.string.music_eq_preset_electronic, listOf(50, 30, 0, 20, 45))
)

/** Draws [source] again with [count] points (the phones have 5 bands, some have 6 or 10) */
private fun resample(source: List<Int>, count: Int): List<Int> {
    if (count <= 0) return emptyList()
    if (source.isEmpty()) return List(count) { 0 }
    if (source.size == count) return source
    return List(count) { index ->
        val x = if (count == 1) 0f else index * (source.size - 1).toFloat() / (count - 1)
        val a = x.toInt().coerceIn(0, source.size - 1)
        val b = (a + 1).coerceAtMost(source.size - 1)
        (source[a] + (source[b] - source[a]) * (x - a)).roundToInt()
    }
}

private fun parsePercents(text: String): List<Int> =
    text.split(',').mapNotNull { it.trim().toIntOrNull()?.coerceIn(-100, 100) }

/**
 * Plag Launcher: what the music player does with the sound: the levels of the rhythm animation (read from the real sound
 * when the phone allows it) and the equalizer. Both are Android audio effects that belong to the audio session of the
 * player, so they are made again every time a new song starts. Only the main thread talks to this object.
 */
object TokitoMusicFx {
    /** How many bars the rhythm animation has */
    const val BANDS = 12

    /** The levels (0 to 1) of the last capture, from the lowest sound to the highest */
    val levels = FloatArray(BANDS)

    /** Counts the captures: the animation reads it, so it draws again when new levels come */
    var frame by mutableIntStateOf(0)
        private set

    /** The levels come from the real sound (false: the animation is made up from the beat of the song) */
    var realSound by mutableStateOf(false)
        private set

    /** The phone has an equalizer for the song that is loaded */
    var eqAvailable by mutableStateOf(false)
        private set

    /** The middle frequency of each band, in Hz (empty: no equalizer yet) */
    var eqFreqs by mutableStateOf<List<Int>>(emptyList())
        private set

    /** The level of each band in percent, from -100 to 100 */
    var eqPercents by mutableStateOf<List<Int>>(emptyList())
        private set

    private var appContext: Context? = null
    private var session = 0
    private var visualizer: Visualizer? = null
    private var equalizer: Equalizer? = null
    private var wantVisualizer = false
    private var eqMin = -1500
    private var eqMax = 1500

    /** Slowly forgets the loudest level, so the bars use the whole height in quiet and in loud songs */
    private var loudest = 0.4f

    fun hasAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    // ----------------------------------------------------------------------------------------------- the session

    /** A song was opened: the effects are made for its audio session */
    fun attach(context: Context, audioSession: Int) {
        releaseAll()
        appContext = context.applicationContext
        session = audioSession
        if (audioSession <= 0) return
        createEqualizer()
        if (wantVisualizer) createVisualizer()
    }

    /** The song was closed */
    fun detach() {
        releaseAll()
        session = 0
    }

    private fun releaseAll() {
        releaseVisualizer()
        val eq = equalizer
        equalizer = null
        if (eq != null) runCatching { eq.release() }
    }

    // ----------------------------------------------------------------------------------------------- the rhythm

    /** The island wants (or does not want any more) the levels of the real sound */
    fun setVisualizer(on: Boolean) {
        wantVisualizer = on
        if (on) {
            if (visualizer == null && session > 0) createVisualizer()
        } else {
            releaseVisualizer()
        }
    }

    private val captureListener = object : Visualizer.OnDataCaptureListener {
        override fun onWaveFormDataCapture(visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}

        override fun onFftDataCapture(visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int) {
            if (fft != null) readFft(fft, samplingRate)
        }
    }

    private fun createVisualizer() {
        val context = appContext ?: return
        if (!hasAudioPermission(context)) {
            realSound = false
            return
        }
        try {
            val v = Visualizer(session)
            val range = Visualizer.getCaptureSizeRange()
            v.setCaptureSize(512.coerceIn(range[0], range[1]))
            val rate = (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(5000)
            v.setDataCaptureListener(captureListener, rate, false, true)
            v.setEnabled(true)
            visualizer = v
            realSound = true
        } catch (t: Throwable) {
            Logger.warning(TAG, "The sound of the song could not be read", t)
            releaseVisualizer()
        }
    }

    private fun releaseVisualizer() {
        val v = visualizer
        visualizer = null
        if (v != null) {
            runCatching { v.setEnabled(false) }
            runCatching { v.setDataCaptureListener(null, 0, false, false) }
            runCatching { v.release() }
        }
        realSound = false
        levels.fill(0f)
    }

    /** The FFT of the capture: bin 0 holds two real numbers, from bin 1 on there is a real and an imaginary byte for each one */
    private fun readFft(fft: ByteArray, samplingRate: Int) {
        val size = fft.size
        if (size < 16) return
        val rate = if (samplingRate > 0) samplingRate / 1000f else 44100f
        val binHz = rate / size
        val lastBin = size / 2 - 1
        val low = 40f
        val high = minOf(14000f, rate / 2f - 1f)
        val ratio = high / low
        var top = 0f
        for (band in 0 until BANDS) {
            val from = (low * ratio.pow(band.toFloat() / BANDS) / binHz).toInt().coerceIn(1, lastBin)
            val to = (low * ratio.pow((band + 1f) / BANDS) / binHz).toInt().coerceIn(from, lastBin)
            var sum = 0f
            for (bin in from..to) {
                sum += hypot(fft[2 * bin].toFloat(), fft[2 * bin + 1].toFloat())
            }
            val magnitude = sum / (to - from + 1)
            //decibels, a little more gain to the high sounds (they are weaker in the music)
            val level = 20f * log10(magnitude + 1f) / 38f * (1f + 0.45f * band / (BANDS - 1))
            levels[band] = level.coerceIn(0f, 1.4f)
            if (levels[band] > top) top = levels[band]
        }
        loudest = maxOf(loudest * 0.996f, top, 0.35f)
        val scale = 0.95f / loudest
        for (band in 0 until BANDS) levels[band] = (levels[band] * scale).coerceIn(0f, 1f)
        frame += 1
    }

    /**
     * The movement that the island makes up when the real sound cannot be read: the bass bars jump on every beat and
     * the high ones on the half beats. It follows the BPM of the song (a song with no BPM uses 100).
     */
    fun simulate(seconds: Float, bpm: Int, level: Int, out: FloatArray) {
        val beat = seconds * (if (bpm > 0) bpm else 100) / 60f
        val kick = exp(-5f * (beat - floor(beat)))
        val half = beat * 2f
        val hat = exp(-8f * (half - floor(half))) * 0.7f
        val power = 0.5f + 0.1f * level.coerceIn(1, 5)
        val count = out.size
        for (i in 0 until count) {
            val x = if (count > 1) i / (count - 1f) else 0f
            val wobble = 0.5f + 0.5f * sin(seconds * (1.9f + i * 0.85f) + i * 1.3f)
            val value = 0.10f + 0.62f * kick * (1f - x) + 0.5f * hat * x + 0.22f * wobble
            out[i] = (value * power + 0.05f).coerceIn(0.04f, 1f)
        }
    }

    // ----------------------------------------------------------------------------------------------- the equalizer

    private fun createEqualizer() {
        try {
            val eq = Equalizer(0, session)
            val count = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            eqMin = range[0].toInt()
            eqMax = range[1].toInt()
            val freqs = List(count) { band -> eq.getCenterFreq(band.toShort()) / 1000 }
            val preset = AllSettings.musicEqPreset.getValue()
            val percents = if (preset in eqPresets.indices) {
                resample(eqPresets[preset].curve, count)
            } else {
                resample(parsePercents(AllSettings.musicEqBands.getValue()), count)
            }
            equalizer = eq
            eqFreqs = freqs
            eqPercents = percents
            eqAvailable = count > 0
            applyBands(eq, percents)
            runCatching { eq.setEnabled(AllSettings.musicEqEnabled.getValue()) }
        } catch (t: Throwable) {
            Logger.warning(TAG, "This phone has no equalizer for the song", t)
            equalizer?.let { runCatching { it.release() } }
            equalizer = null
            eqAvailable = false
            eqFreqs = emptyList()
            eqPercents = emptyList()
        }
    }

    private fun applyBands(eq: Equalizer, percents: List<Int>) {
        val down = -eqMin
        percents.forEachIndexed { band, percent ->
            val level = if (percent >= 0) percent * eqMax / 100 else percent * down / 100
            runCatching { eq.setBandLevel(band.toShort(), level.coerceIn(eqMin, eqMax).toShort()) }
        }
    }

    fun setEqEnabled(on: Boolean) {
        AllSettings.musicEqEnabled.save(on)
        equalizer?.let { eq -> runCatching { eq.setEnabled(on) } }
    }

    /** One of the ready curves */
    fun setEqPreset(index: Int) {
        val preset = eqPresets.getOrNull(index) ?: return
        val percents = resample(preset.curve, if (eqFreqs.isNotEmpty()) eqFreqs.size else 5)
        eqPercents = percents
        equalizer?.let { applyBands(it, percents) }
        AllSettings.musicEqPreset.save(index)
        AllSettings.musicEqBands.save(percents.joinToString(","))
    }

    /** The player is moving a band (the sound changes at once, the choice is kept by [saveEq] when the finger is lifted) */
    fun setEqBand(index: Int, percent: Int) {
        val list = eqPercents.toMutableList()
        if (index !in list.indices) return
        list[index] = percent.coerceIn(-100, 100)
        eqPercents = list
        equalizer?.let { applyBands(it, list) }
        AllSettings.musicEqPreset.updateState(-1)
    }

    fun saveEq() {
        AllSettings.musicEqPreset.save(-1)
        AllSettings.musicEqBands.save(eqPercents.joinToString(","))
    }
}
