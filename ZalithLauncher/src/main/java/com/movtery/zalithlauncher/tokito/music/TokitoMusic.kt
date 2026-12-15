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

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "TokitoMusic"

/** The shelves of the music tab */
enum class MusicCategory(@StringRes val nameRes: Int, @StringRes val descRes: Int) {
    CHILL(R.string.music_cat_chill, R.string.music_cat_chill_desc),
    RETRO(R.string.music_cat_retro, R.string.music_cat_retro_desc),

    /** Plag Launcher: the songs that the phone already has (the music library of Android) */
    DEVICE(R.string.music_cat_device, R.string.music_cat_device_desc),

    /** Plag Launcher: the songs that the player imported with the file picker */
    IMPORTED(R.string.music_cat_imported, R.string.music_cat_imported_desc)
}

enum class MusicRepeat { OFF, ALL, ONE }

/**
 * One song. All of them are original: they were synthesized for this launcher (tools/dev/music/gen_music.py),
 * there are no samples and no copied melodies.
 *
 * @param badge a short text written on the cover (empty for the original songs)
 * @param level how intense it is, from 1 to 5 (the speed of the little equalizer and the glow of the cover)
 */
data class MusicTrack(
    val id: String,
    @RawRes val raw: Int,
    @StringRes val title: Int,
    val category: MusicCategory,
    val bpm: Int,
    val level: Int,
    val colorA: Color,
    val colorB: Color,
    val badge: String = "",
    /** Plag Launcher: a song of the phone or imported by the player has its own name (the original ones use [title]) */
    val name: String? = null,
    val artist: String = "",
    /** Plag Launcher: where a song of the phone or imported by the player is (content address); null: it is inside the app */
    val uri: String? = null
)

/**
 * Tokito Launcher: the music player of the menus.
 *
 * It is used by the launcher (the music plays while the home screen is open) and by the game menu (it plays while the menu
 * is open, or until the player pauses it). Every process has its own player. Only the main thread talks to it.
 *
 * The player can be turned off in the launcher settings ([AllSettings.menuMusicEnabled]).
 */
object TokitoMusic {
    val tracks: List<MusicTrack> = listOf(
        MusicTrack("chill_horizonte", R.raw.tk_chill_horizonte, R.string.music_track_chill_horizonte, MusicCategory.CHILL, 84, 1,
            Color(0xFF11998E), Color(0xFF38EF7D)),
        MusicTrack("chill_luar", R.raw.tk_chill_luar, R.string.music_track_chill_luar, MusicCategory.CHILL, 76, 1,
            Color(0xFF4568DC), Color(0xFFB06AB3)),
        MusicTrack("retro_aventura", R.raw.tk_retro_aventura, R.string.music_track_retro_aventura, MusicCategory.RETRO, 138, 2,
            Color(0xFFFC5C7D), Color(0xFF6A82FB)),
        MusicTrack("retro_nivel", R.raw.tk_retro_nivel, R.string.music_track_retro_nivel, MusicCategory.RETRO, 150, 3,
            Color(0xFF00C6FF), Color(0xFF0072FF))
    )

    /** Plag Launcher: the songs that the phone has (filled by [scanDevice]) */
    var deviceTracks by mutableStateOf<List<MusicTrack>>(emptyList())
        private set

    /** Plag Launcher: the launcher is reading the music library of the phone */
    var scanning by mutableStateOf(false)
        private set

    /** Plag Launcher: the songs that the player imported (the launcher keeps where they are, it does not copy the files) */
    var importedTracks by mutableStateOf<List<MusicTrack>>(emptyList())
        private set

    private var importedRead = false

    /** The original songs, the imported ones and the ones of the phone */
    fun allTracks(): List<MusicTrack> = tracks + importedTracks + deviceTracks

    fun byCategory(category: MusicCategory?): List<MusicTrack> =
        if (category == null) allTracks() else allTracks().filter { it.category == category }

    /** The song that is loaded (null: nothing was played yet) */
    var current by mutableStateOf<MusicTrack?>(null)
        private set

    /** The sound is coming out now */
    var playing by mutableStateOf(false)
        private set

    /** The song is being opened */
    var preparing by mutableStateOf(false)
        private set

    var durationMs by mutableLongStateOf(0L)
        private set

    var shuffle by mutableStateOf(false)
        private set

    var repeat by mutableStateOf(MusicRepeat.ALL)
        private set

    private var settingsRead = false
    private var player: MediaPlayer? = null
    private var appContext: Context? = null
    private var queue: List<MusicTrack> = tracks

    /** The player wants sound: the menu is open or the player pressed play */
    private var wantPlaying = false

    /** The player pressed pause by hand: the menu does not start the music again by itself */
    private var userPaused = false

    private var fade = 1f

    /** The launcher paused the song because it left the screen (it goes on when the launcher comes back) */
    private var pausedByHide = false

    //the fades run on a handler, not on an animator: an animator stops ticking when the app is not on the screen
    private val handler = Handler(Looper.getMainLooper())
    private var fadeStep: Runnable? = null

    private fun readSettings() {
        if (settingsRead) return
        settingsRead = true
        shuffle = AllSettings.menuMusicShuffle.getValue()
        repeat = MusicRepeat.entries.getOrElse(AllSettings.menuMusicRepeat.getValue()) { MusicRepeat.ALL }
    }

    private fun isEnabled() = AllSettings.menuMusicEnabled.getValue()

    // ------------------------------------------------------------------------------------------------- what the player does

    /** The player chose a song (it becomes the playlist: the songs of the shelf that is open) */
    fun play(context: Context, track: MusicTrack, playlist: List<MusicTrack> = tracks) {
        appContext = context.applicationContext
        readSettings()
        queue = playlist.ifEmpty { tracks }
        userPaused = false
        startTrack(track)
    }

    /** Play / pause button */
    fun toggle(context: Context) {
        appContext = context.applicationContext
        readSettings()
        val p = player
        when {
            playing -> {
                userPaused = true
                pauseSoft()
            }
            p != null && current != null -> {
                userPaused = false
                resumeSoft()
            }
            else -> {
                userPaused = false
                startFirst()
            }
        }
    }

    fun next(context: Context) {
        appContext = context.applicationContext
        readSettings()
        val list = queue.ifEmpty { tracks }
        val cur = current
        val next = when {
            shuffle && list.size > 1 -> list.filter { it.id != cur?.id }.random()
            cur == null -> list.first()
            else -> {
                val index = list.indexOfFirst { it.id == cur.id }
                list[(index + 1).mod(list.size)]
            }
        }
        userPaused = false
        startTrack(next)
    }

    /** Like the music apps: after 3 seconds the button goes back to the start of the song, before it goes to the one before */
    fun previous(context: Context) {
        appContext = context.applicationContext
        readSettings()
        if (positionMs() > 3000L) {
            runCatching { player?.seekTo(0) }
            return
        }
        val list = queue.ifEmpty { tracks }
        val cur = current
        val prev = when {
            cur == null -> list.first()
            else -> {
                val index = list.indexOfFirst { it.id == cur.id }
                list[(index - 1).mod(list.size)]
            }
        }
        userPaused = false
        startTrack(prev)
    }

    fun seekTo(fraction: Float) {
        val duration = durationMs
        if (duration <= 0L) return
        runCatching { player?.seekTo((duration * fraction.coerceIn(0f, 1f)).toInt()) }
    }

    fun positionMs(): Long = runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0L

    fun toggleShuffle() {
        shuffle = !shuffle
        AllSettings.menuMusicShuffle.save(shuffle)
    }

    fun cycleRepeat() {
        repeat = when (repeat) {
            MusicRepeat.OFF -> MusicRepeat.ALL
            MusicRepeat.ALL -> MusicRepeat.ONE
            MusicRepeat.ONE -> MusicRepeat.OFF
        }
        AllSettings.menuMusicRepeat.save(repeat.ordinal)
        runCatching { player?.isLooping = repeat == MusicRepeat.ONE }
    }

    /** The volume of the settings (or the value of the slider that is being moved) */
    fun applyVolume(percent: Int? = null) {
        val level = (percent ?: AllSettings.menuMusicVolume.getValue()).coerceIn(0, 100) / 100f
        val v = fade * level * level
        runCatching { player?.setVolume(v, v) }
    }

    /** Everything stops and the memory of the player is released */
    fun stop() {
        cancelFade()
        pausedByHide = false
        wantPlaying = false
        playing = false
        preparing = false
        release()
        current = null
        durationMs = 0L
    }

    // ------------------------------------------------------------------------------------------------- menus

    /** The game menu was opened */
    fun menuOpened(context: Context) {
        if (!isEnabled() || !AllSettings.menuMusicInGame.getValue() || userPaused) return
        appContext = context.applicationContext
        readSettings()
        if (player != null && current != null) resumeSoft() else startFirst()
    }

    /** The game menu was closed (the music goes on if the player asked for it) */
    fun menuClosed() {
        if (AllSettings.menuMusicKeepPlaying.getValue()) return
        if (wantPlaying || playing) pauseSoft()
    }

    /** The launcher is on the screen again: only a song that the launcher itself paused goes on, nothing starts by itself */
    fun launcherShown(context: Context) {
        if (!pausedByHide) return
        pausedByHide = false
        if (!isEnabled() || userPaused) return
        appContext = context.applicationContext
        if (player != null && current != null) resumeSoft()
    }

    /** The launcher left the screen (another app, the game): the sound stops now, with no fade that could be left half done */
    fun launcherHidden() {
        if (!wantPlaying && !playing) return
        pausedByHide = true
        wantPlaying = false
        cancelFade()
        runCatching { player?.pause() }
        playing = false
    }

    /** The music was turned off in the settings */
    fun disabledInSettings() {
        userPaused = false
        stop()
    }

    // ------------------------------------------------------------------------------------------------- the phone and the imports

    /** A cover with colors that come from the name of the song (the same song always has the same cover) */
    private fun customTrack(id: String, uri: String, name: String, artist: String, category: MusicCategory): MusicTrack {
        val hue = ((name + artist).hashCode() and 0x7fffffff) % 360
        val a = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue.toFloat(), 0.62f, 0.86f)))
        val b = Color(android.graphics.Color.HSVToColor(floatArrayOf(((hue + 45) % 360).toFloat(), 0.72f, 0.62f)))
        return MusicTrack(
            id = id, raw = 0, title = 0, category = category, bpm = 0, level = 2,
            colorA = a, colorB = b, name = name, artist = artist, uri = uri
        )
    }

    private fun String.oneLine() = replace('\t', ' ').replace('\n', ' ').replace('\r', ' ')

    /** Reads the list of imported songs (only the first time) */
    fun loadImported() {
        if (importedRead) return
        importedRead = true
        importedTracks = AllSettings.menuMusicImported.getValue()
            .lineSequence()
            .mapNotNull { line ->
                val parts = line.split('\t')
                val uri = parts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val name = parts.getOrNull(1).orEmpty().ifBlank { Uri.parse(uri).lastPathSegment ?: uri }
                customTrack("imp:$uri", uri, name, parts.getOrNull(2).orEmpty(), MusicCategory.IMPORTED)
            }
            .toList()
    }

    private fun saveImported() {
        AllSettings.menuMusicImported.save(
            importedTracks.joinToString("\n") { track ->
                listOf(track.uri.orEmpty(), (track.name ?: "").oneLine(), track.artist.oneLine()).joinToString("\t")
            }
        )
    }

    private fun displayNameOf(context: Context, uri: Uri): String {
        val fromProvider = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val whole = fromProvider ?: uri.lastPathSegment ?: uri.toString()
        return whole.substringBeforeLast('.', whole).ifBlank { whole }
    }

    /** The player picked songs in the file picker: they go to the "Imported" shelf. Returns how many are new. */
    suspend fun importSongs(context: Context, uris: List<Uri>): Int {
        loadImported()
        val app = context.applicationContext
        val added = withContext(Dispatchers.IO) {
            val known = importedTracks.mapNotNull { it.uri }.toMutableSet()
            val list = ArrayList<MusicTrack>()
            for (uri in uris) {
                val text = uri.toString()
                if (!known.add(text)) continue
                //the right to read the file stays after the launcher is closed
                runCatching { app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                var tagTitle: String? = null
                var artist = ""
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(app, uri)
                    tagTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty()
                } catch (t: Throwable) {
                    Logger.warning(TAG, "No tags in $text", t)
                } finally {
                    runCatching { retriever.release() }
                }
                val name = tagTitle?.takeIf { it.isNotBlank() } ?: displayNameOf(app, uri)
                list.add(customTrack("imp:$text", text, name, artist, MusicCategory.IMPORTED))
            }
            list
        }
        if (added.isNotEmpty()) {
            importedTracks = importedTracks + added
            saveImported()
        }
        return added.size
    }

    /** Takes a song out of the "Imported" shelf (the file itself is not touched) */
    fun removeImported(track: MusicTrack) {
        if (current?.id == track.id) stop()
        importedTracks = importedTracks.filter { it.id != track.id }
        saveImported()
    }

    /**
     * Reads the media library of the whole phone: the songs, and also the MP4 files (many people keep their songs as MP4
     * videos, only the sound is played). It needs the permission to read media, and the screen asks for it.
     * Returns how many songs were found.
     */
    suspend fun scanDevice(context: Context): Int {
        val app = context.applicationContext
        scanning = true
        val found = withContext(Dispatchers.IO) {
            val list = ArrayList<MusicTrack>()
            val audio = if (Build.VERSION.SDK_INT >= 29) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            //every sound of at least 20 seconds that is not a ringtone, a notification or an alarm
            readMedia(
                app, audio, "dev", MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
                "${MediaStore.Audio.Media.DURATION} >= 20000 AND ${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
                    "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND ${MediaStore.Audio.Media.IS_ALARM} = 0",
                "", list
            )
            val video = if (Build.VERSION.SDK_INT >= 29) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
            readMedia(
                app, video, "mp4", MediaStore.Video.Media._ID, MediaStore.Video.Media.TITLE, MediaStore.Video.Media.ARTIST,
                "${MediaStore.Video.Media.MIME_TYPE} = 'video/mp4' AND ${MediaStore.Video.Media.DURATION} >= 20000",
                "MP4", list
            )
            list.sortBy { it.name.orEmpty().lowercase() }
            list
        }
        deviceTracks = found
        scanning = false
        return found.size
    }

    /** Adds the files of one collection of the media library to [out] ([artistFallback] is used when the file has no artist) */
    private fun readMedia(
        app: Context,
        collection: Uri,
        prefix: String,
        idName: String,
        titleName: String,
        artistName: String,
        selection: String,
        artistFallback: String,
        out: MutableList<MusicTrack>
    ) {
        try {
            app.contentResolver.query(collection, arrayOf(idName, titleName, artistName), selection, null, null)?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(idName)
                val titleColumn = cursor.getColumnIndexOrThrow(titleName)
                val artistColumn = cursor.getColumnIndexOrThrow(artistName)
                while (cursor.moveToNext() && out.size < 3000) {
                    val id = cursor.getLong(idColumn)
                    val title = cursor.getString(titleColumn).orEmpty().ifBlank { "#$id" }
                    val artist = cursor.getString(artistColumn).orEmpty()
                        .let { if (it == "<unknown>" || it.isBlank()) artistFallback else it }
                    out.add(
                        customTrack(
                            "$prefix:$id",
                            ContentUris.withAppendedId(collection, id).toString(),
                            title,
                            artist,
                            MusicCategory.DEVICE
                        )
                    )
                }
            }
        } catch (t: Throwable) {
            Logger.warning(TAG, "Could not read $prefix of the phone", t)
        }
    }

    // ------------------------------------------------------------------------------------------------- inside

    private fun startFirst() {
        readSettings()
        val first = current ?: tracks.random()
        queue = tracks.filter { it.category == first.category }
        startTrack(first)
    }

    private fun startTrack(track: MusicTrack) {
        val ctx = appContext ?: return
        release()
        current = track
        durationMs = 0L
        wantPlaying = true
        preparing = true
        playing = false
        val mp = MediaPlayer()
        try {
            val custom = track.uri
            if (custom != null) {
                //a song of the phone or imported by the player
                mp.setDataSource(ctx, Uri.parse(custom))
            } else {
                ctx.resources.openRawResourceFd(track.raw).use { afd ->
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
            }
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.isLooping = repeat == MusicRepeat.ONE
            mp.setOnPreparedListener { p ->
                if (player !== p) return@setOnPreparedListener
                preparing = false
                durationMs = p.duration.toLong()
                //Plag Launcher: the equalizer and the rhythm animation work on the audio session of this song
                runCatching { TokitoMusicFx.attach(ctx, p.audioSessionId) }
                if (wantPlaying) {
                    fade = 0f
                    applyVolume()
                    p.start()
                    playing = true
                    fadeTo(1f, 600L)
                }
            }
            mp.setOnCompletionListener { p ->
                if (player === p) onCompleted()
            }
            mp.setOnErrorListener { p, what, extra ->
                Logger.warning(TAG, "Player error $what/$extra")
                if (player === p) {
                    playing = false
                    preparing = false
                }
                true
            }
            player = mp
            mp.prepareAsync()
        } catch (t: Throwable) {
            Logger.warning(TAG, "Could not open the song ${track.id}", t)
            runCatching { mp.release() }
            player = null
            preparing = false
            playing = false
        }
    }

    private fun onCompleted() {
        val list = queue.ifEmpty { tracks }
        val cur = current
        if (repeat == MusicRepeat.OFF && !shuffle && cur != null && list.lastOrNull()?.id == cur.id) {
            //the end of the playlist
            playing = false
            wantPlaying = false
            return
        }
        appContext?.let { next(it) }
    }

    private fun pauseSoft(ms: Long = 350L) {
        wantPlaying = false
        fadeTo(0f, ms) {
            runCatching { player?.pause() }
            playing = false
        }
    }

    private fun resumeSoft() {
        val p = player ?: return
        wantPlaying = true
        if (p.isPlaying && playing) {
            fadeTo(1f, 350L)
            return
        }
        runCatching {
            applyVolume()
            p.start()
            playing = true
        }
        fadeTo(1f, 450L)
    }

    private fun fadeTo(target: Float, ms: Long, onEnd: () -> Unit = {}) {
        cancelFade()
        val from = fade
        if (ms <= 0L || from == target) {
            fade = target
            applyVolume()
            onEnd()
            return
        }
        val started = SystemClock.uptimeMillis()
        val step = object : Runnable {
            override fun run() {
                val k = ((SystemClock.uptimeMillis() - started).toFloat() / ms).coerceIn(0f, 1f)
                fade = from + (target - from) * k
                applyVolume()
                if (k >= 1f) {
                    fadeStep = null
                    onEnd()
                } else {
                    handler.postDelayed(this, 16L)
                }
            }
        }
        fadeStep = step
        handler.post(step)
    }

    private fun cancelFade() {
        fadeStep?.let { handler.removeCallbacks(it) }
        fadeStep = null
    }

    private fun release() {
        cancelFade()
        val p = player
        player = null
        TokitoMusicFx.detach()
        if (p != null) {
            runCatching { p.setOnCompletionListener(null) }
            runCatching { p.setOnPreparedListener(null) }
            runCatching { p.release() }
        }
    }
}
