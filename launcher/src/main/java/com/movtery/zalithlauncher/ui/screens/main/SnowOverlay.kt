// Modificado por 71x7 (2026). GPL-3.0
package com.movtery.zalithlauncher.ui.screens.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import java.util.Calendar
import kotlin.random.Random

private class Flake(val x: Float, val y: Float, val speed: Float, val radius: Float)

/** Nieve del 1 de diciembre al 6 de enero. No intercepta toques. */
@Composable
internal fun SnowOverlay() {
    val inSeason = remember {
        val now = Calendar.getInstance()
        val month = now.get(Calendar.MONTH)
        month == Calendar.DECEMBER ||
            (month == Calendar.JANUARY && now.get(Calendar.DAY_OF_MONTH) <= 6)
    }
    if (!inSeason) return

    val flakes = remember {
        List(70) {
            Flake(Random.nextFloat(), Random.nextFloat(),
                0.04f + Random.nextFloat() * 0.08f, 1f + Random.nextFloat() * 2f)
        }
    }
    var seconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { seconds = (it - start) / 1_000_000_000f }
    }
    val color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.35f)
    Canvas(Modifier.fillMaxSize()) {
        flakes.forEach {
            val y = (it.y + seconds * it.speed) % 1f
            drawCircle(color, it.radius * density, Offset(it.x * size.width, y * size.height))
        }
    }
}
