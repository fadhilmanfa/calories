package com.muhammadfadhil0.calories.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlin.math.floor
import kotlin.math.pow

private const val COUNT_MS = 1400

/**
 * [value] shown as rolling digit wheels, like a mechanical counter: counts up from 0 once [start] is true,
 * and rolls from the old to the new value when [value] changes afterwards.
 */
@Composable
fun RollingNumber(
    value: Int,
    start: Boolean,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(start, value) {
        if (!start) shown.snapTo(0f)
        else shown.animateTo(value.toFloat(), tween(COUNT_MS, easing = FastOutSlowInEasing))
    }

    // Tabular figures so every wheel is the same width and the number doesn't wobble while rolling.
    // No trimming, so every line of a wheel is exactly one line height tall.
    val digitStyle = style.copy(
        fontFeatureSettings = "tnum",
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    )
    // Wheel count is fixed by the target, so the layout keeps its final width the whole time.
    val columns = value.coerceAtLeast(0).toString().length
    Row(modifier) {
        for (place in columns - 1 downTo 0) {
            DigitWheel(
                position = { wheelPosition(shown.value, place) },
                // Leading wheels stay hidden until the count reaches them, so there are no leading zeros.
                visibility = { if (place == 0) 1f else (shown.value - (10f.pow(place) - 1f)).coerceIn(0f, 1f) },
                style = digitStyle,
                color = color
            )
        }
    }
}

/**
 * Odometer position of the wheel for 10^[place]: whole digit plus a fraction that only moves while every
 * wheel to its right is rolling from 9 to 0, as on a mechanical counter.
 */
private fun wheelPosition(value: Float, place: Int): Float {
    val unit = 10f.pow(place)
    val digit = floor(value / unit) % 10f
    if (place == 0) return digit + (value - floor(value))
    val carry = (value % unit - (unit - 1f)).coerceIn(0f, 1f)
    return digit + carry
}

@Composable
private fun DigitWheel(position: () -> Float, visibility: () -> Float, style: TextStyle, color: Color) {
    // Bottom of the wheel window, written during measure and read when drawing the clip.
    val baseline = remember { floatArrayOf(0f) }
    Layout(
        content = { for (d in 0..9) Text("$d", style = style, color = color, softWrap = false) },
        modifier = Modifier
            .graphicsLayer { alpha = visibility() }
            // Window ends at the baseline: digits rolling in from below stay hidden instead of
            // showing through the empty line space over the "remaining" caption.
            .drawWithContent { clipRect(bottom = baseline[0]) { this@drawWithContent.drawContent() } }
    ) { measurables, constraints ->
        val digits = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val width = digits.maxOf { it.width }
        val height = digits[0].height
        val firstBaseline = digits[0][FirstBaseline]
        // Round digits (0, 3, 6, 8, 9) dip a little below the baseline; leave room so they aren't cut.
        baseline[0] = firstBaseline + style.fontSize.toPx() * 0.06f
        layout(width, height, mapOf(FirstBaseline to firstBaseline)) {
            digits.forEachIndexed { digit, placeable ->
                // Position is read only in the layer block, so rolling never recomposes or re-measures.
                placeable.placeWithLayer(0, 0) {
                    // Signed distance from the window in digits, wrapped so 0 follows 9.
                    val offset = (digit - position()).let { it - 10f * floor((it + 5f) / 10f) }
                    translationY = offset * height
                    alpha = if (offset > -1f && offset < 1f) 1f else 0f
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RollingNumberPreview() {
    CaloriesTheme(dynamicColor = false) {
        RollingNumber(
            value = 1250,
            start = true,
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(24.dp)
        )
    }
}
