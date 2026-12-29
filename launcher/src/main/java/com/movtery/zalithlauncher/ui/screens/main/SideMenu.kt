// Modificado por 71x7 (2026). GPL-3.0
package com.movtery.zalithlauncher.ui.screens.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey

@Composable
internal fun SideMenu(
    mainScreenKey: Any?,
    onHome: () -> Unit,
    onDownload: () -> Unit,
    onMultiplayer: () -> Unit,
    onFiles: () -> Unit,
    onSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(88.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .verticalScroll(rememberScrollState())
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SideButton(R.drawable.ic_home_filled, stringResource(R.string.generic_main_menu),
            mainScreenKey == null || mainScreenKey is NormalNavKey.LauncherMain, onHome)
        SideButton(R.drawable.ic_download_2_filled, stringResource(R.string.generic_download),
            mainScreenKey is NestedNavKey.Download, onDownload)
        SideButton(R.drawable.ic_group_filled, stringResource(R.string.terracotta),
            mainScreenKey is NormalNavKey.Multiplayer, onMultiplayer)
        SideButton(R.drawable.ic_folder_filled, "Archivos", false, onFiles)
        SideButton(R.drawable.ic_settings_filled, stringResource(R.string.generic_setting),
            mainScreenKey is NestedNavKey.Settings, onSettings)
        var panel by remember { mutableStateOf(0) }
        SideButton(R.drawable.ic_info_outlined, "Noticias", false) { panel = 1 }
        SideButton(R.drawable.ic_group_filled, "Favoritos", false) { panel = 2 }
        if (panel == 1) NewsDialog { panel = 0 }
        if (panel == 2) FavoritesDialog { panel = 0 }
        //Aviso exigido por las condiciones adicionales de la licencia
        Text("Versión modificada no oficial", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SideButton(icon: Int, text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val content = if (selected) colors.surface else colors.onSurface
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.onSurface else colors.surfaceContainer)
            .clickable { if (!selected) onClick() }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = content)
        Text(text, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall)
    }
}
