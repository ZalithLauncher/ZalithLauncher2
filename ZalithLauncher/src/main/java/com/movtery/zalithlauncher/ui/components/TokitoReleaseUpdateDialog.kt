/*
 * Plag Launcher release update notice.
 */
package com.movtery.zalithlauncher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.movtery.zalithlauncher.tokito.TokitoReleaseInfo

@Composable
fun TokitoReleaseUpdateDialog(
    release: TokitoReleaseInfo,
    onDismiss: () -> Unit,
    onOpenRelease: () -> Unit
) {
    val uriHandler = LocalUriHandler.current
    var showDownloadDetails by remember(release.tagName) { mutableStateOf(false) }
    val downloadAsset = release.assets.firstOrNull { it.fileName.endsWith(".apk", ignoreCase = true) }
        ?: release.assets.firstOrNull()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 10.dp
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF174D38), Color(0xFF0B2926))
                            )
                        )
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        for (index in 0 until 22) {
                            val x = (index * 67f + 19f) % size.width
                            val y = (index * 31f + 11f) % size.height
                            drawCircle(
                                color = Color.White.copy(alpha = 0.24f),
                                radius = if (index % 4 == 0) 2.2f else 1.2f,
                                center = androidx.compose.ui.geometry.Offset(x, y)
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "PLAG LAUNCHER",
                            color = Color.White.copy(alpha = 0.82f),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "NOVA ATUALIZAÇÃO",
                            color = Color.White,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = release.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Versão ${release.tagName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = release.body.ifBlank {
                            "Uma nova versão do Plag Launcher foi publicada."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 7,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showDownloadDetails) {
                        Text(
                            text = downloadAsset?.fileName ?: "Nenhum arquivo anexado a esta versão.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                runCatching {
                                    uriHandler.openUri(downloadAsset?.downloadUrl ?: release.htmlUrl)
                                }
                                onOpenRelease()
                            }
                        ) {
                            Text("GitHub")
                        }
                    } else {
                        Button(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showDownloadDetails = true }
                        ) {
                            Text("Baixar")
                        }
                    }
                    TextButton(
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        onClick = onDismiss
                    ) {
                        Text("Cancelar")
                    }
                }
            }
        }
    }
}
