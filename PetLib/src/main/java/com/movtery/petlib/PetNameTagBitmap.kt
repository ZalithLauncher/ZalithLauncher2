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

package com.movtery.petlib

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import java.io.ByteArrayOutputStream
import kotlin.math.ceil

/** 将单行名称预合成为非预乘 PNG，文字与背景共用一张纹理。 */
internal object PetNameTagBitmap {
    private const val TEXT_SIZE = 32f
    private const val PADDING_X = 6f
    private const val PADDING_Y = 3f

    fun compose(text: String): ByteArray {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = TEXT_SIZE
            typeface = Typeface.DEFAULT
        }
        val metrics = paint.fontMetrics
        val textWidth = paint.measureText(text)
        val width = ceil(textWidth + PADDING_X * 2f).toInt().coerceAtLeast(1)
        val height = ceil(metrics.bottom - metrics.top + PADDING_Y * 2f).toInt().coerceAtLeast(1)
        val bitmap = createBitmap(width, height)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.argb(64, 0, 0, 0))
            val baseline = (height - metrics.bottom - metrics.top) * 0.5f
            canvas.drawText(text, (width - textWidth) * 0.5f, baseline, paint)
            return ByteArrayOutputStream(width * height).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    "Failed to encode NameTag bitmap."
                }
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
