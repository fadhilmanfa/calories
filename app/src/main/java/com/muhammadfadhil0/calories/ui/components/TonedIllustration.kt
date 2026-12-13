package com.muhammadfadhil0.calories.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

// Tone markers used as fill or stroke colours in toned illustration drawables (e.g. illustration_mountains.xml).
private val MARKER_DARK = Color(0xFF0B63CF)
private val MARKER_LIGHT = Color(0xFFC6E0FD)
private val MARKER_WHITE = Color(0xFFFCFCFD)

/**
 * Draws a vector illustration whose fills are the three tone markers above, recoloured to the current
 * colour scheme, so it follows dynamic colour and dark mode: outlines → primary, tints → primaryContainer,
 * whites → background (the illustration's white areas cover the shapes behind them, so they must match the page).
 */
@Composable
fun TonedIllustration(
    @DrawableRes id: Int,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    background: Color = MaterialTheme.colorScheme.background
) {
    val source = ImageVector.vectorResource(id)
    val dark = MaterialTheme.colorScheme.primary
    val light = MaterialTheme.colorScheme.primaryContainer
    val toned = remember(source, dark, light, background) {
        source.recoloured(mapOf(MARKER_DARK to dark, MARKER_LIGHT to light, MARKER_WHITE to background))
    }
    Image(
        imageVector = toned,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.FillWidth
    )
}

private fun ImageVector.recoloured(colors: Map<Color, Color>): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = defaultWidth,
        defaultHeight = defaultHeight,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight
    )
    fun swap(brush: Brush?): Brush? = (brush as? SolidColor)?.let { SolidColor(colors[it.value] ?: it.value) } ?: brush
    fun ImageVector.Builder.copy(group: VectorGroup) {
        for (node in group) when (node) {
            is VectorGroup -> group(
                name = node.name,
                rotate = node.rotation,
                pivotX = node.pivotX,
                pivotY = node.pivotY,
                scaleX = node.scaleX,
                scaleY = node.scaleY,
                translationX = node.translationX,
                translationY = node.translationY,
                clipPathData = node.clipPathData
            ) { copy(node) }
            is VectorPath -> addPath(
                pathData = node.pathData,
                pathFillType = node.pathFillType,
                name = node.name,
                fill = swap(node.fill),
                fillAlpha = node.fillAlpha,
                stroke = swap(node.stroke),
                strokeAlpha = node.strokeAlpha,
                strokeLineWidth = node.strokeLineWidth,
                strokeLineCap = node.strokeLineCap,
                strokeLineJoin = node.strokeLineJoin,
                strokeLineMiter = node.strokeLineMiter
            )
        }
    }
    builder.copy(root)
    return builder.build()
}

@Preview(showBackground = true)
@Composable
private fun TonedIllustrationPreview() {
    CaloriesTheme(dynamicColor = false) {
        TonedIllustration(R.drawable.illustration_mountains, Modifier.fillMaxWidth().padding(16.dp))
    }
}
