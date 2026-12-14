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

package com.movtery.zalithlauncher.tokito

import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.path.DOWNLOAD_OKHTTP_CLIENT
import com.movtery.zalithlauncher.path.createRequestBuilder
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException

private const val TAG = "TokitoMaintenance"

/**
 * What the launcher knows about the maintenance mode.
 *
 * @param active the maintenance mode is on for this version of the launcher: it shows the maintenance screen and nothing else opens
 * @param checking the notice file is being read now
 * @param offline the notice file could not be read: [active] is what the launcher remembered from the last answer
 */
data class TokitoMaintenanceState(
    val active: Boolean = false,
    val title: String = "",
    val message: String = "",
    val url: String? = null,
    val checking: Boolean = false,
    val offline: Boolean = false
)

/**
 * Plag Launcher: the maintenance mode. When the launcher has bugs and failures that are being fixed, the creators turn it on
 * for everybody with one line of the notice file of the repository (`"maintenance": true` in `tokito-update.json`, see the
 * README). Every launcher that has this feature then shows a red screen "Em manutenção" and nothing else opens, and the
 * game cannot be started. The creators (a phone with the admin license of TokiAuth) keep using the launcher.
 *
 * There is no server: the launcher reads the same small file as the announcements (the file of its own branch). It reads it
 * every time it opens and every 10 minutes while it is on the screen, and it remembers the answer, so a launcher that is
 * opened without internet stays closed too (the memory is believed for 3 days, then the launcher opens again).
 * The maintenance can be only for the old versions: `"maintenanceUpToVersionCode": 1` in the file puts only the launchers with
 * version code 1 or less (r0.0.1) in maintenance, the newer ones open normally (0 or no line: all versions).
 * Versions that do not have this feature (before r0.0.2) can only show the announcement of the same file.
 */
object TokitoMaintenance {
    /** While the launcher is on the screen it reads the file again every 10 minutes */
    private const val RECHECK_MS = 10L * 60L * 1000L

    /** A maintenance that the launcher remembers is believed for 3 days without news from the repository */
    private const val REMEMBER_MS = 3L * 24L * 60L * 60L * 1000L

    private const val MAX_CHARS = 64 * 1024

    private val _state = MutableStateFlow(remembered())
    val state: StateFlow<TokitoMaintenanceState> = _state.asStateFlow()

    /** The maintenance mode is on and this phone is not one of the creators: nothing of the launcher may open */
    fun blocks(): Boolean = _state.value.active && !TokiAuthLicense.hasAdmin()

    /** The maintenance is for this version of the launcher (the file may limit it to the versions up to a version code) */
    private fun appliesToThisVersion(upTo: Int): Boolean = upTo <= 0 || BuildConfig.VERSION_CODE <= upTo

    /** The last answer of the repository, as the launcher kept it */
    private fun remembered(): TokitoMaintenanceState {
        if (!AllSettings.maintenanceOn.getValue()) return TokitoMaintenanceState()
        if (!appliesToThisVersion(AllSettings.maintenanceUpTo.getValue())) return TokitoMaintenanceState()
        val stamp = AllSettings.maintenanceStamp.getValue()
        val now = System.currentTimeMillis()
        //a clock that went back is not a reason to open the launcher
        val believed = stamp <= 0L || stamp > now || now - stamp <= REMEMBER_MS
        if (!believed) return TokitoMaintenanceState()
        return TokitoMaintenanceState(
            active = true,
            title = AllSettings.maintenanceTitle.getValue(),
            message = AllSettings.maintenanceMessage.getValue(),
            url = AllSettings.maintenanceUrl.getValue().takeIf { it.startsWith("https://") }
        )
    }

    /** Reads the notice file now and updates the state (it never throws: without internet the memory is used) */
    suspend fun check() {
        _state.update { it.copy(checking = true) }
        val now = System.currentTimeMillis()
        val json = withContext(Dispatchers.IO) {
            try {
                //a new address every minute, so the cache of the server does not keep an old answer
                val request = createRequestBuilder(TokitoNotices.NOTICE_URL + "?t=" + now / 60_000L)
                    .header("Cache-Control", "no-cache")
                    .build()
                DOWNLOAD_OKHTTP_CLIENT.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) throw IOException("HTTP " + response.code)
                    response.body?.string()?.take(MAX_CHARS)?.let { JSONObject(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                //no internet, a private repository, a broken file: the memory decides
                Logger.warning(TAG, "Could not look for the maintenance mode", e)
                null
            }
        }
        if (json != null) accept(json, now) else failed()
    }

    /** Reads the file when the launcher opens and again every 10 minutes (run it while the launcher is on the screen) */
    suspend fun watch() {
        while (true) {
            check()
            delay(RECHECK_MS)
        }
    }

    private fun accept(json: JSONObject, now: Long) {
        val on = json.optBoolean("maintenance", false)
        val upTo = json.optInt("maintenanceUpToVersionCode", 0)
        //on for the repository, but maybe only for the older versions: a newer one opens normally
        val active = on && appliesToThisVersion(upTo)
        val title = if (on) TokitoNotices.localized(json, "title").orEmpty() else ""
        val message = if (on) TokitoNotices.localized(json, "message").orEmpty() else ""
        val url = if (on) json.optString("url").takeIf { it.startsWith("https://") } else null
        AllSettings.maintenanceOn.save(on)
        AllSettings.maintenanceUpTo.save(upTo)
        AllSettings.maintenanceTitle.save(title)
        AllSettings.maintenanceMessage.save(message)
        AllSettings.maintenanceUrl.save(url.orEmpty())
        AllSettings.maintenanceStamp.save(now)
        _state.value = TokitoMaintenanceState(active = active, title = title, message = message, url = url)
    }

    private fun failed() {
        val kept = remembered()
        _state.value = kept.copy(offline = kept.active)
    }
}
