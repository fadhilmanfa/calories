package com.muhammadfadhil0.calories.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

private const val FADE_MS = 300

/** False while a surrounding [LoadingFade] is loading or still fading in; lets content start its own animation after. */
val LocalContentRevealed = compositionLocalOf { true }

/**
 * Shows [AppLoader] over [content] until [loaded], then fades the loader out and the content in.
 * [content] is always composed (draw it at its final size while loading so nothing jumps).
 *
 * The fade waits until the content has been drawn once: on cold start that first frame can take over
 * a second, and a fade started with it would finish inside that one frame and never be seen.
 */
@Composable
fun LoadingFade(
    loaded: Boolean,
    modifier: Modifier = Modifier,
    loaderAlignment: Alignment = Alignment.Center,
    loaderModifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    // Already loaded on first composition (previews, cached data): no fade.
    val alpha = remember { Animatable(if (loaded) 1f else 0f) }
    var showLoader by remember { mutableStateOf(!loaded) }

    LaunchedEffect(loaded) {
        // Loading again (e.g. Analysis switching Day/Week/Month): bring the loader back.
        if (!loaded) {
            alpha.snapTo(0f)
            showLoader = true
            return@LaunchedEffect
        }
        if (alpha.value == 1f) return@LaunchedEffect
        withFrameNanos {} // the frame that composes and draws the content
        withFrameNanos {} // the first frame after it, so the animation clock starts once things are smooth
        alpha.animateTo(1f, tween(FADE_MS))
        showLoader = false
    }

    Box(modifier) {
        Box(Modifier.graphicsLayer { this.alpha = alpha.value }) {
            CompositionLocalProvider(LocalContentRevealed provides !showLoader) { content() }
        }
        if (showLoader) Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { this.alpha = 1f - alpha.value },
            contentAlignment = loaderAlignment
        ) { AppLoader(loaderModifier) }
    }
}

@Preview(showBackground = true)
@Composable
private fun LoadingFadePreview() {
    CaloriesTheme(dynamicColor = false) {
        LoadingFade(loaded = false) {
            Box(Modifier.fillMaxWidth().height(120.dp)) {
                Text("Content", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
