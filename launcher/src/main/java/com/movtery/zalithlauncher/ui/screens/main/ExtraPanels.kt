// Modificado por 71x7 (2026). GPL-3.0
package com.movtery.zalithlauncher.ui.screens.main

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL

private const val NEWS_URL = "https://launchercontent.mojang.com/v2/javaPatchNotes.json"

private fun loadNews(): List<Pair<String, String>> {
    val connection = URL(NEWS_URL).openConnection().apply {
        connectTimeout = 10_000
        readTimeout = 10_000
    }
    val text = connection.getInputStream().bufferedReader().use { it.readText() }
    val entries = JSONObject(text).getJSONArray("entries")
    return (0 until entries.length())
        .map { entries.getJSONObject(it) }
        .sortedByDescending { it.optString("date") }
        .take(15)
        .map { it.optString("title") to it.optString("shortText") }
}

@Composable
internal fun NewsDialog(onClose: () -> Unit) {
    var news by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val result = withContext(Dispatchers.IO) { runCatching { loadNews() } }
        news = result.getOrNull()
        failed = result.isFailure
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Cerrar") } },
        title = { Text("Noticias de Minecraft") },
        text = {
            val list = news
            when {
                failed -> Text("No se pudieron cargar las noticias.")
                list == null -> CircularProgressIndicator()
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(list) { (title, summary) ->
                        Column {
                            Text(title, style = MaterialTheme.typography.titleSmall)
                            Text(summary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    )
}

@Composable
internal fun FavoritesDialog(onClose: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("71x7_favoritos", Context.MODE_PRIVATE) }
    var servers by remember {
        mutableStateOf(prefs.getStringSet("servers", emptySet()).orEmpty().sorted())
    }
    var input by remember { mutableStateOf("") }
    fun save(list: List<String>) {
        servers = list.distinct().sorted()
        prefs.edit().putStringSet("servers", servers.toSet()).apply()
    }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text("Cerrar") } },
        title = { Text("Servidores favoritos") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(input, { input = it }, Modifier.weight(1f),
                        singleLine = true, placeholder = { Text("IP o dominio") })
                    TextButton(onClick = {
                        if (input.isNotBlank()) save(servers + input.trim())
                        input = ""
                    }) { Text("Añadir") }
                }
                LazyColumn {
                    items(servers) { server ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(server, Modifier.weight(1f))
                            TextButton(onClick = {
                                val clipboard = context.getSystemService(ClipboardManager::class.java)
                                clipboard.setPrimaryClip(ClipData.newPlainText("servidor", server))
                            }) { Text("Copiar") }
                            TextButton(onClick = { save(servers - server) }) { Text("Quitar") }
                        }
                    }
                }
            }
        }
    )
}
