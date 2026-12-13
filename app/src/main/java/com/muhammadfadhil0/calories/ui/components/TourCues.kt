package com.muhammadfadhil0.calories.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch

/**
 * A sheet the tour needs answered: swipe down, scrim tap and Back are refused and make it jump, so
 * the user sees it still waits for them. [content] gets `closeThen`, which hides it and then runs
 * the given action; only that closes it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequiredBottomSheet(content: @Composable (closeThen: (() -> Unit) -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val jumpPx = with(LocalDensity.current) { 28.dp.toPx() }
    val jump = remember { Animatable(0f) }
    val nudge: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.Reject)
        scope.launch {
            repeat(2) { hop ->
                jump.animateTo(-jumpPx / (hop + 1), tween(120, easing = FastOutSlowInEasing))
                jump.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
            }
        }
    }
    // Set by closeThen; until then every hide is refused.
    var answered by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { value -> (answered || value != SheetValue.Hidden).also { if (!it) nudge() } }
    )
    val closeThen: (() -> Unit) -> Unit = { action ->
        answered = true
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }
    ModalBottomSheet(
        onDismissRequest = nudge,
        sheetState = sheetState,
        modifier = Modifier.graphicsLayer { translationY = jump.value }
    ) {
        content(closeThen)
    }
}

/** Tour tip inside a sheet, telling the user what to tap next. */
@Composable
fun TourTip(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

/**
 * A ring that keeps growing out of the element while [active]. Sheets are their own window, which
 * the tour's spotlight can't reach, so inside them the tour points with this instead.
 */
@Composable
fun Modifier.tourPulse(active: Boolean): Modifier {
    val progress by rememberInfiniteTransition(label = "tourPulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_200), RepeatMode.Restart),
        label = "tourPulseProgress"
    )
    if (!active) return this
    val color = MaterialTheme.colorScheme.primary
    return drawBehind {
        val grow = 10.dp.toPx() * progress
        drawRoundRect(
            color = color.copy(alpha = 1f - progress),
            topLeft = Offset(-grow, -grow),
            size = Size(size.width + grow * 2, size.height + grow * 2),
            cornerRadius = CornerRadius(size.height / 2 + grow),
            style = Stroke(width = 3.dp.toPx())
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun TourCuesPreview() {
    CaloriesTheme(dynamicColor = false) {
        Column(Modifier.padding(24.dp)) {
            TourTip("Tap Save to add it to today.")
            Button(onClick = {}, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).tourPulse(true)) { Text("Save") }
        }
    }
}
