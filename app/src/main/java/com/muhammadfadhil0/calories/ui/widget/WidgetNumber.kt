package com.muhammadfadhil0.calories.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.ui.unit.Dp
import androidx.core.content.res.ResourcesCompat
import com.muhammadfadhil0.calories.R

/**
 * [text] in League Gothic as a white mask cropped to the digits' ink, as large as fits [maxWidth] x
 * [maxHeight] (so more digits come out smaller). Glance Text only knows system fonts; the mask is
 * tinted with ColorFilter so day/night follows without re-rendering. A [bleed] share of the ink is
 * cut off the bottom, for numbers meant to run past the card's edge.
 */
internal fun renderNumber(context: Context, text: String, maxWidth: Dp, maxHeight: Dp, bleed: Float = 0f): Bitmap {
    val density = context.resources.displayMetrics.density
    val widthPx = (maxWidth.value * density).coerceAtLeast(1f)
    val heightPx = (maxHeight.value * density).coerceAtLeast(1f) / (1f - bleed)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = ResourcesCompat.getFont(context, R.font.league_gothic)
        textSize = 100f
        color = Color.WHITE
    }
    val bounds = Rect()
    paint.getTextBounds(text, 0, text.length, bounds)
    val scale = minOf(widthPx / bounds.width(), heightPx / bounds.height())
    paint.textSize = 100f * scale
    paint.getTextBounds(text, 0, text.length, bounds)
    val bitmap = Bitmap.createBitmap(
        bounds.width().coerceAtLeast(1),
        (bounds.height() * (1f - bleed)).toInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888
    )
    Canvas(bitmap).drawText(text, -bounds.left.toFloat(), -bounds.top.toFloat(), paint)
    return bitmap
}
