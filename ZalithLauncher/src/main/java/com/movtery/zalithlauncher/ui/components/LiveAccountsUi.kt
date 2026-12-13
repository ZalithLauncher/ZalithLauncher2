/*
 * Tokito Launcher
 * Based on Zalith Launcher 2, Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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

package com.movtery.zalithlauncher.ui.components

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import android.Manifest
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import com.movtery.zalithlauncher.ui.components.NeonSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.setting.AllSettings
import com.movtery.zalithlauncher.tokito.LiveAccount
import com.movtery.zalithlauncher.tokito.LiveAccountStatus
import com.movtery.zalithlauncher.tokito.LiveAccounts
import com.movtery.zalithlauncher.tokito.LiveDeviceCode
import com.movtery.zalithlauncher.tokito.LiveDevicePoll
import com.movtery.zalithlauncher.tokito.StreamPlatform
import com.movtery.zalithlauncher.tokito.TokitoPerf
import com.movtery.zalithlauncher.tokito.TokitoStream
import com.movtery.zalithlauncher.tokito.TokitoVoiceBridge
import kotlinx.coroutines.delay

private const val TWITCH_CONSOLE = "https://dev.twitch.tv/console/apps"
private const val GOOGLE_CONSOLE = "https://console.cloud.google.com/apis/credentials"

/** Which window of the sign-in is open */
private sealed interface LiveDialog {
    /** The player types what the platform asks for (the Client ID of the app of the player) */
    data class ClientId(val platform: StreamPlatform) : LiveDialog

    /** The code that the player types on the page of the platform */
    data class Device(val platform: StreamPlatform) : LiveDialog

    /** The @name of TikTok */
    data object TikTok : LiveDialog
}

/** What the sign-in window shows */
private sealed interface DeviceUi {
    data object Starting : DeviceUi
    data class Waiting(val code: LiveDeviceCode) : DeviceUi
    data class Done(val name: String) : DeviceUi
    data object Denied : DeviceUi
    data object Expired : DeviceUi
    data object NoChannel : DeviceUi
    data object Failed : DeviceUi
}

/**
 * Plag Launcher: the accounts that allow the Live mode. Twitch and YouTube use the real sign-in of the platform
 * (a code that the player types on the page of the platform), TikTok keeps only the @name (it cannot be confirmed).
 */
@Composable
fun LiveAccountsCard(modifier: Modifier = Modifier) {
    val accounts = LiveAccounts.accounts()
    var dialog by remember { mutableStateOf<LiveDialog?>(null) }

    //the platforms are asked once when the panel opens: keys renewed, accounts that were refused marked
    LaunchedEffect(Unit) { LiveAccounts.refreshAll() }

    PanelBlock(title = stringResource(R.string.live_accounts_title), modifier = modifier) {
        Text(
            text = stringResource(R.string.live_accounts_intro),
            style = MaterialTheme.typography.bodySmall
        )
        StreamPlatform.entries.forEach { platform ->
            LiveAccountRow(
                platform = platform,
                account = accounts.firstOrNull { it.platform == platform },
                onSignIn = {
                    dialog = when {
                        platform == StreamPlatform.TIKTOK -> LiveDialog.TikTok
                        LiveAccounts.hasClient(platform) -> LiveDialog.Device(platform)
                        else -> LiveDialog.ClientId(platform)
                    }
                },
                onSignOut = { LiveAccounts.signOut(platform) }
            )
        }
        Text(
            text = stringResource(R.string.live_accounts_honest),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    when (val open = dialog) {
        is LiveDialog.ClientId -> LiveClientDialog(
            platform = open.platform,
            onDone = { dialog = LiveDialog.Device(open.platform) },
            onClose = { dialog = null }
        )
        is LiveDialog.Device -> LiveDeviceDialog(
            platform = open.platform,
            onEditClient = { dialog = LiveDialog.ClientId(open.platform) },
            onClose = { dialog = null }
        )
        LiveDialog.TikTok -> LiveTikTokDialog(onClose = { dialog = null })
        null -> Unit
    }
}

@Composable
private fun LiveAccountRow(
    platform: StreamPlatform,
    account: LiveAccount?,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(platform.labelRes),
                style = MaterialTheme.typography.titleSmall
            )
            val line: String
            val color = when {
                account == null -> {
                    line = stringResource(R.string.live_account_not_signed)
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                account.status == LiveAccountStatus.EXPIRED -> {
                    line = stringResource(R.string.live_status_expired, account.name)
                    MaterialTheme.colorScheme.error
                }
                account.status == LiveAccountStatus.UNVERIFIED -> {
                    line = stringResource(R.string.live_status_unverified, account.name)
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                else -> {
                    line = stringResource(R.string.live_status_ok, account.name)
                    MaterialTheme.colorScheme.primary
                }
            }
            Text(text = line, style = MaterialTheme.typography.bodySmall, color = color)
        }
        if (account == null || account.status == LiveAccountStatus.EXPIRED) {
            Button(shape = PlagCorners.buttonShape, onClick = onSignIn) { Text(stringResource(R.string.live_sign_in), maxLines = 1) }
        }
        if (account != null) {
            OutlinedButton(shape = PlagCorners.buttonShape, onClick = onSignOut) { Text(stringResource(R.string.live_sign_out), maxLines = 1) }
        }
    }
}

/** The Client ID (and, for Google, the Client secret) of the app that the player created on the platform */
@Composable
private fun LiveClientDialog(platform: StreamPlatform, onDone: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val twitch = platform == StreamPlatform.TWITCH
    var id by remember { mutableStateOf(if (twitch) LiveAccounts.twitchClientId() else LiveAccounts.googleClientId()) }
    var secret by remember { mutableStateOf(LiveAccounts.googleClientSecret()) }
    var wrong by remember { mutableStateOf(false) }

    SimpleAlertDialog(
        title = stringResource(if (twitch) R.string.live_client_title_twitch else R.string.live_client_title_google),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(if (twitch) R.string.live_client_help_twitch else R.string.live_client_help_google),
                    style = MaterialTheme.typography.bodySmall
                )
                IconTextButton(
                    onClick = { TokitoStream.openUrl(context, if (twitch) TWITCH_CONSOLE else GOOGLE_CONSOLE) },
                    painter = painterResource(R.drawable.ic_link),
                    text = stringResource(R.string.live_client_open_console)
                )
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = id,
                    onValueChange = {
                        id = it
                        wrong = false
                    },
                    singleLine = true,
                    isError = wrong,
                    label = { Text(stringResource(R.string.live_client_id)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                )
                if (!twitch) {
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth(),
                        value = secret,
                        onValueChange = {
                            secret = it
                            wrong = false
                        },
                        singleLine = true,
                        isError = wrong,
                        label = { Text(stringResource(R.string.live_client_secret)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                    )
                }
                if (wrong) {
                    Text(
                        text = stringResource(R.string.live_client_wrong),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmText = stringResource(R.string.live_client_save),
        onConfirm = {
            val valid = if (twitch) LiveAccounts.isValidTwitchClient(id) else LiveAccounts.isValidGoogleClient(id, secret)
            if (!valid) {
                wrong = true
            } else {
                if (twitch) LiveAccounts.saveTwitchClient(id) else LiveAccounts.saveGoogleClient(id, secret)
                onDone()
            }
        },
        onCancel = onClose,
        onDismissRequest = onClose
    )
}

/** Shows the code, opens the page of the platform and waits for the player to allow it */
@Composable
private fun LiveDeviceDialog(platform: StreamPlatform, onEditClient: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var ui by remember { mutableStateOf<DeviceUi>(DeviceUi.Starting) }
    var attempt by remember { mutableIntStateOf(0) }

    //leaving the window cancels the waiting
    LaunchedEffect(platform, attempt) {
        ui = DeviceUi.Starting
        val started = LiveAccounts.startDevice(platform)
        if (started == null) {
            ui = DeviceUi.Failed
            return@LaunchedEffect
        }
        ui = DeviceUi.Waiting(started)
        var wait = started.intervalSec
        while (true) {
            delay(wait * 1000L)
            if (System.currentTimeMillis() > started.expiresAtMs) {
                ui = DeviceUi.Expired
                return@LaunchedEffect
            }
            when (val poll = LiveAccounts.pollDevice(started)) {
                LiveDevicePoll.Pending -> Unit
                LiveDevicePoll.SlowDown -> wait += 5
                is LiveDevicePoll.Done -> {
                    ui = DeviceUi.Done(poll.account.name)
                    delay(1500)
                    onClose()
                    return@LaunchedEffect
                }
                LiveDevicePoll.Denied -> {
                    ui = DeviceUi.Denied
                    return@LaunchedEffect
                }
                LiveDevicePoll.Expired -> {
                    ui = DeviceUi.Expired
                    return@LaunchedEffect
                }
                LiveDevicePoll.NoChannel -> {
                    ui = DeviceUi.NoChannel
                    return@LaunchedEffect
                }
                LiveDevicePoll.Failed -> {
                    ui = DeviceUi.Failed
                    return@LaunchedEffect
                }
            }
        }
    }

    val now = ui
    SimpleAlertDialog(
        title = stringResource(R.string.live_device_title, stringResource(platform.labelRes)),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (now) {
                    DeviceUi.Starting -> {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                        Text(
                            text = stringResource(R.string.live_device_starting),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    is DeviceUi.Waiting -> {
                        Text(
                            text = stringResource(R.string.live_device_step),
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            modifier = Modifier.fillMaxWidth(),
                            text = now.code.userCode,
                            style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 4.sp),
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                        IconTextButton(
                            onClick = {
                                TokitoStream.copy(context, now.code.userCode)
                                Toast.makeText(context, R.string.live_device_copied, Toast.LENGTH_SHORT).show()
                            },
                            painter = painterResource(R.drawable.ic_content_copy_filled),
                            text = stringResource(R.string.live_device_copy)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = stringResource(R.string.live_device_waiting),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    is DeviceUi.Done -> Text(
                        text = stringResource(R.string.live_device_done, now.name),
                        color = MaterialTheme.colorScheme.primary
                    )
                    DeviceUi.Denied -> Text(stringResource(R.string.live_device_denied))
                    DeviceUi.Expired -> Text(stringResource(R.string.live_device_expired))
                    DeviceUi.NoChannel -> Text(
                        stringResource(
                            if (platform == StreamPlatform.YOUTUBE) R.string.live_device_no_channel_youtube
                            else R.string.live_device_no_channel_twitch
                        )
                    )
                    DeviceUi.Failed -> Text(stringResource(R.string.live_device_failed))
                }
                if (now == DeviceUi.Failed || now == DeviceUi.Denied) {
                    IconTextButton(
                        onClick = onEditClient,
                        painter = painterResource(R.drawable.ic_edit_outlined),
                        text = stringResource(R.string.live_device_change_client)
                    )
                }
            }
        },
        confirmText = stringResource(
            when (now) {
                is DeviceUi.Waiting -> R.string.live_device_open
                is DeviceUi.Done -> R.string.generic_confirm
                else -> R.string.live_device_retry
            }
        ),
        onConfirm = {
            when (now) {
                is DeviceUi.Waiting -> TokitoStream.openUrl(context, now.code.verifyUrl)
                is DeviceUi.Done -> onClose()
                DeviceUi.Starting -> Unit
                else -> attempt++
            }
        },
        onCancel = onClose,
        //tapping outside does not close it: the player is on another page, writing the code
        onDismissRequest = {}
    )
}

/** TikTok: no sign-in for other apps exists, so only the @name is kept */
@Composable
private fun LiveTikTokDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(LiveAccounts.account(StreamPlatform.TIKTOK)?.name.orEmpty()) }
    var wrong by remember { mutableStateOf(false) }

    SimpleAlertDialog(
        title = stringResource(R.string.stream_tiktok),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.live_tiktok_help),
                    style = MaterialTheme.typography.bodySmall
                )
                IconTextButton(
                    onClick = {
                        if (!TokitoStream.openApp(context, StreamPlatform.TIKTOK.packages)) {
                            TokitoStream.openUrl(context, StreamPlatform.TIKTOK.webUrl)
                        }
                    },
                    painter = painterResource(R.drawable.ic_play_arrow_filled),
                    text = stringResource(R.string.live_tiktok_open)
                )
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = name,
                    onValueChange = {
                        name = it
                        wrong = false
                    },
                    singleLine = true,
                    isError = wrong,
                    prefix = { Text("@") },
                    label = { Text(stringResource(R.string.live_tiktok_name)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii)
                )
                if (wrong) {
                    Text(
                        text = stringResource(R.string.live_tiktok_bad),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmText = stringResource(R.string.live_tiktok_save),
        onConfirm = {
            if (LiveAccounts.linkTikTok(name)) onClose() else wrong = true
        },
        onCancel = onClose,
        onDismissRequest = onClose
    )
}

/** Headphones plugged in or not (the voice bridge only works with them). Updates by itself when they change */
@Composable
private fun rememberHeadsetConnected(): Boolean {
    val context = LocalContext.current
    var connected by remember { mutableStateOf(TokitoVoiceBridge.headsetConnected(context)) }
    DisposableEffect(context) {
        val audio = context.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                connected = TokitoVoiceBridge.headsetConnected(context)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                connected = TokitoVoiceBridge.headsetConnected(context)
            }
        }
        runCatching { audio?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { audio?.unregisterAudioDeviceCallback(callback) } }
    }
    return connected
}

@Composable
private fun RowScope.VoiceChip(selected: Boolean, labelRes: Int, onClick: () -> Unit) {
    FilterChip(
        modifier = Modifier.weight(1f),
        selected = selected,
        onClick = onClick,
        label = { Text(text = stringResource(labelRes), maxLines = 1) }
    )
}

/**
 * Plag Launcher: how the player talks while live. The mode says what is used (only the game, the Simple Voice Chat
 * mod, or a Discord call), and "My voice in the live" plays the microphone inside the sound of the game (with
 * headphones), so a live that records the sound of the game carries the voice too. See [TokitoVoiceBridge].
 *
 * @param onOpenMods opens the mods to look for the voice mod (null where it makes no sense, like inside the game)
 * @param showShortcuts shows the button of the Discord app (or of the voice mod) under the description of the mode
 */
@Composable
fun LiveVoiceControls(onOpenMods: (() -> Unit)? = null, showShortcuts: Boolean = true) {
    val context = LocalContext.current
    val mode = AllSettings.liveVoiceMode.state
    val bridgeSaved = AllSettings.liveVoiceBridge.state
    var micGranted by remember { mutableStateOf(TokitoVoiceBridge.hasMicPermission(context)) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
    }
    val headset = rememberHeadsetConnected()
    val supported = TokitoVoiceBridge.supported()
    val canBridge = supported && mode != TokitoVoiceBridge.MODE_DISCORD
    val bridgeOn = bridgeSaved && canBridge

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VoiceChip(mode == TokitoVoiceBridge.MODE_GAME, R.string.live_voice_chip_game) {
                AllSettings.liveVoiceMode.save(TokitoVoiceBridge.MODE_GAME)
            }
            VoiceChip(mode == TokitoVoiceBridge.MODE_SVC, R.string.live_voice_chip_svc) {
                AllSettings.liveVoiceMode.save(TokitoVoiceBridge.MODE_SVC)
            }
            VoiceChip(mode == TokitoVoiceBridge.MODE_DISCORD, R.string.live_voice_chip_discord) {
                AllSettings.liveVoiceMode.save(TokitoVoiceBridge.MODE_DISCORD)
            }
        }
        Text(
            text = stringResource(
                when (mode) {
                    TokitoVoiceBridge.MODE_SVC -> R.string.live_voice_desc_svc
                    TokitoVoiceBridge.MODE_DISCORD -> R.string.live_voice_desc_discord
                    else -> R.string.live_voice_desc_game
                }
            ),
            style = MaterialTheme.typography.bodySmall
        )
        if (showShortcuts) when (mode) {
            TokitoVoiceBridge.MODE_DISCORD -> IconTextButton(
                onClick = { TokitoStream.openDiscord(context) },
                painter = painterResource(R.drawable.ic_link),
                text = stringResource(R.string.stream_open_discord)
            )
            TokitoVoiceBridge.MODE_SVC -> if (onOpenMods != null) {
                IconTextButton(
                    onClick = onOpenMods,
                    painter = painterResource(R.drawable.ic_extension_outlined),
                    text = stringResource(R.string.stream_find_voice_mod)
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.live_voice_bridge),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = stringResource(
                        when {
                            !supported -> R.string.live_voice_bridge_old_android
                            !canBridge -> R.string.live_voice_bridge_blocked
                            else -> R.string.live_voice_bridge_desc
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = bridgeOn,
                enabled = canBridge,
                onCheckedChange = { on ->
                    if (on && !micGranted) askMic.launch(Manifest.permission.RECORD_AUDIO)
                    AllSettings.liveVoiceBridge.save(on)
                }
            )
        }
        if (bridgeOn) {
            if (!micGranted) {
                Text(
                    text = stringResource(R.string.live_voice_mic_no),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                IconTextButton(
                    onClick = { askMic.launch(Manifest.permission.RECORD_AUDIO) },
                    painter = painterResource(R.drawable.ic_check),
                    text = stringResource(R.string.stream_mic_allow)
                )
            }
            Text(
                text = stringResource(if (headset) R.string.live_voice_headset_ok else R.string.live_voice_headset_no),
                style = MaterialTheme.typography.bodySmall,
                color = if (headset) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (TokitoVoiceBridge.running) {
                Text(
                    text = stringResource(R.string.live_voice_bridge_running),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** A few lines for the Stream page of the in-game menu: the accounts and whether the launcher noticed the live */
@Composable
fun LiveGameStatus() {
    val accounts = LiveAccounts.accounts()
    Text(
        text = if (accounts.isEmpty()) {
            stringResource(R.string.live_game_no_accounts)
        } else {
            stringResource(
                R.string.live_game_accounts,
                accounts.map { stringResource(it.platform.labelRes) + " " + it.name }.joinToString(", ")
            )
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (TokitoPerf.detectedLive) {
        Text(
            text = stringResource(R.string.live_game_detected),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
