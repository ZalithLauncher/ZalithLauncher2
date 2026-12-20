/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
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

package com.movtery.zalithlauncher.ui.screens.content.account

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.movtery.zalithlauncher.ui.components.LocalImage
import com.movtery.zalithlauncher.ui.components.rememberLocalImageModel
import java.io.File
import kotlinx.coroutines.CancellationException

@Composable
fun StaticPetModelView(
    spec: WardrobeThumbnailSpec,
    renderer: WardrobeThumbnailRenderer,
    renderWidthPx: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val thumbnail by produceState<File?>(null, spec.stateKey, renderer, renderWidthPx) {
        value = try {
            renderer.render(spec, renderWidthPx)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val model = rememberLocalImageModel(thumbnail)
    if (model == null) {
        Box(modifier)
    } else {
        LocalImage(
            modifier = modifier.graphicsLayer {
                scaleX = 1.45f
                scaleY = 1.45f
            },
            model = model,
            crossfade = false,
            contentDescription = contentDescription
        )
    }
}
