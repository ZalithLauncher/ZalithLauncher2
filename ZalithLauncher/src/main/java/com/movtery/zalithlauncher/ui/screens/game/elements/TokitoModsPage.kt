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

package com.movtery.zalithlauncher.ui.screens.game.elements

import com.movtery.zalithlauncher.ui.theme.PlagCorners
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.movtery.zalithlauncher.ui.components.NeonSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.tokito.InstalledItem
import com.movtery.zalithlauncher.tokito.ModrinthHit
import com.movtery.zalithlauncher.tokito.ModrinthKind
import com.movtery.zalithlauncher.tokito.ModsMessage
import com.movtery.zalithlauncher.tokito.TokitoModrinth
import com.movtery.zalithlauncher.tokito.TokitoRestart
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Plag Launcher: the "Mods and Textures" tab of the game menu.
 *
 * Left: what is in the folder of this version (a mod has a switch; turning it on or off asks for a quick restart of
 * the game). Right: search on Modrinth for mods, textures (resource packs) and shaders that fit the version of the
 * game and its loader, with a button to get them. Required dependencies come along, and the game is asked to restart
 * only after a mod (textures and shaders are picked in the options of the game, no restart needed).
 */
@Composable
internal fun TokitoModsPage(
    version: Version,
    modifier: Modifier = Modifier
) {
    val info = remember(version) { version.getVersionInfo() }
    val gameVersion = info?.minecraftVersion.orEmpty()
    val loaders = remember(info) { TokitoModrinth.loadersOf(info) }
    val loaderName = info?.primaryLoader?.loader?.displayName.orEmpty()
    val gameDir = remember(version) { version.getGameDir() }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    var kind by remember { mutableStateOf(ModrinthKind.MOD) }
    var query by remember { mutableStateOf("") }
    var hits by remember { mutableStateOf<List<ModrinthHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<ModsMessage?>(null) }
    var token by remember { mutableIntStateOf(0) }
    var files by remember { mutableStateOf<List<InstalledItem>>(emptyList()) }
    var installedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refresh by remember { mutableIntStateOf(0) }

    //the lists read the folder again when the kind changes, a switch is used or an install ends
    val finished = TokitoModrinth.doneCount
    LaunchedEffect(kind, refresh, finished) {
        val (list, ids) = withContext(Dispatchers.IO) {
            TokitoModrinth.installed(gameDir, kind) to TokitoModrinth.installedIds(gameDir, kind)
        }
        files = list
        installedIds = ids
    }

    fun search() {
        token += 1
        val mine = token
        searching = true
        searchError = null
        scope.launch {
            val result = runCatching { TokitoModrinth.search(kind, query, gameVersion, loaders) }
            if (mine != token) return@launch
            searching = false
            result
                .onSuccess {
                    hits = it
                    if (it.isEmpty()) searchError = ModsMessage(R.string.mods_none)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    hits = emptyList()
                    searchError = ModsMessage(R.string.mods_err_network)
                }
        }
    }

    //the most downloaded ones of the kind show up before the player types anything
    LaunchedEffect(kind) {
        if (TokitoModrinth.busyId == null) TokitoModrinth.message = null
        hits = emptyList()
        query = ""
        search()
    }

    val noLoader = kind == ModrinthKind.MOD && loaders.isEmpty()
    val status = TokitoModrinth.message ?: searchError

    //Plag Launcher: the menu is a small panel now: two panes when it is wide, one pane at a time (with a switch) when narrow
    var showSearch by remember { mutableStateOf(true) }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val wide = maxWidth >= 640.dp
        //------------------------------------------------------------------------------------------- installed
        val installedPane: @Composable ColumnScope.() -> Unit = {
            SectionTitle(stringResource(R.string.mods_installed, files.size))
            if (noLoader) {
                Text(
                    text = stringResource(R.string.mods_no_loader),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            if (files.isEmpty()) {
                Text(
                    text = stringResource(R.string.mods_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(files, key = { it.file.absolutePath }) { item ->
                        InstalledRow(
                            item = item,
                            canToggle = kind == ModrinthKind.MOD,
                            onToggle = { enabled ->
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) { TokitoModrinth.setEnabled(item, enabled) }
                                    refresh += 1
                                    if (ok) {
                                        TokitoRestart.ask(TokitoRestart.Reason.MOD, item.title)
                                    } else {
                                        TokitoModrinth.message = ModsMessage(R.string.mods_err_write)
                                    }
                                }
                            }
                        )
                    }
                }
            }
            if (kind == ModrinthKind.MOD && files.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.mods_toggle_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        //---------------------------------------------------------------------------------------------- search
        val searchPane: @Composable ColumnScope.() -> Unit = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModrinthKind.entries.forEach { entry ->
                    FilterChip(
                        selected = entry == kind,
                        onClick = { kind = entry },
                        label = { Text(stringResource(entry.labelRes)) }
                    )
                }
            }
            OutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = query,
                onValueChange = { query = it.take(80) },
                singleLine = true,
                shape = RoundedCornerShape(PlagCorners.of(16.dp)),
                placeholder = { Text(stringResource(R.string.mods_search_hint)) },
                leadingIcon = {
                    Icon(
                        modifier = Modifier.size(20.dp),
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    if (searching) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        TextButton(shape = PlagCorners.buttonShape, onClick = {
                            keyboard?.hide()
                            search()
                        }) {
                            Text(stringResource(R.string.mods_search))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    search()
                })
            )
            if (status != null) {
                Text(
                    text = stringResource(status.res, *status.args),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            } else if (query.isBlank() && hits.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.mods_popular,
                        listOf(gameVersion, loaderName.takeIf { kind.needsLoader }.orEmpty())
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(hits, key = { it.id }) { hit ->
                    HitRow(
                        hit = hit,
                        installed = hit.id in installedIds,
                        busy = TokitoModrinth.busyId == hit.id,
                        anyBusy = TokitoModrinth.busyId != null,
                        onGet = {
                            TokitoModrinth.startInstall(hit, kind, gameVersion, loaders, gameDir)
                        }
                    )
                }
            }
            Text(
                text = stringResource(R.string.mods_source),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    content = installedPane
                )
                Column(
                    modifier = Modifier
                        .weight(1.4f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    content = searchPane
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = showSearch,
                        onClick = { showSearch = true },
                        label = { Text(stringResource(R.string.mods_search)) }
                    )
                    FilterChip(
                        selected = !showSearch,
                        onClick = { showSearch = false },
                        label = { Text(stringResource(R.string.mods_installed, files.size)) }
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    content = if (showSearch) searchPane else installedPane
                )
            }
        }
    }
}

@Composable
private fun InstalledRow(
    item: InstalledItem,
    canToggle: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PlagCorners.of(12.dp)))
            .background(cs.surfaceVariant.copy(alpha = 0.45f))
            .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            modifier = Modifier.weight(1f),
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (item.enabled) cs.onSurface else cs.onSurfaceVariant.copy(alpha = 0.6f)
        )
        if (canToggle) {
            Switch(checked = item.enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun HitRow(
    hit: ModrinthHit,
    installed: Boolean,
    busy: Boolean,
    anyBusy: Boolean,
    onGet: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PlagCorners.of(14.dp)))
            .background(cs.surfaceVariant.copy(alpha = 0.45f))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AsyncImage(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(PlagCorners.of(10.dp)))
                .background(cs.surfaceContainerHigh),
            model = hit.iconUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = hit.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(R.string.mods_by, hit.author, compactCount(hit.downloads)),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = hit.description,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        when {
            installed -> Text(
                text = stringResource(R.string.mods_got),
                style = MaterialTheme.typography.labelMedium,
                color = cs.primary
            )
            busy -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            else -> FilledTonalButton(
                shape = PlagCorners.buttonShape,
                onClick = onGet,
                enabled = !anyBusy,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)
            ) {
                Text(stringResource(R.string.mods_get))
            }
        }
    }
}

/** 1200 → "1.2K", 3400000 → "3.4M" */
private fun compactCount(value: Long): String = when {
    value >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    value >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}
