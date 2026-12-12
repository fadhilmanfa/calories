package com.muhammadfadhil0.calories.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Job
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

@Composable
fun HomeMainBottomSheet(
    modifier: Modifier = Modifier,

    bottomPadding: Dp = 0.dp, // space the sheet reserves for whatever overlaps its bottom (the nav bar)
    maxExpand: Dp = 200.dp, // how far the sheet can be pulled up; set to the height of what it should cover
    content: @Composable ColumnScope.() -> Unit
) {
    val maxPx = with(LocalDensity.current) { maxExpand.toPx() }
    // Plain state, updated synchronously on every drag delta so the sheet tracks the finger with no lag.
    // Saveable so the sheet stays pulled up after a full-screen page (e.g. Edit) closes.
    var up by rememberSaveable { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    var settle by remember { mutableStateOf<Job?>(null) }
    val dragState = rememberDraggableState { delta -> up = (up - delta).coerceIn(0f, maxPx) }

    fun settleTo(velocity: Float) {
        // A fast flick decides the direction; a slow release snaps to the nearer end.
        val open = if (abs(velocity) > 300f) velocity < 0 else up > maxPx / 2
        settle = scope.launch {
            // Carry the flick's velocity into a soft spring so release feels continuous.
            animate(
                initialValue = up,
                targetValue = if (open) maxPx else 0f,
                initialVelocity = -velocity,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
            ) { value, _ -> up = value.coerceIn(0f, maxPx) }
        }
    }

    // The scrolling content would swallow drags, so it hands them to the sheet first:
    // up-drags open the sheet before the content scrolls, down-drags close it once the content is at the top.
    val nestedScroll = remember(maxPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y >= 0 || up >= maxPx) return Offset.Zero
                settle?.cancel()
                val used = minOf(-available.y, maxPx - up)
                up += used
                return Offset(0f, -used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0 || up <= 0f) return Offset.Zero
                settle?.cancel()
                val used = minOf(available.y, up)
                up -= used
                return Offset(0f, used)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (up <= 0f || up >= maxPx) return Velocity.Zero
                settleTo(available.y)
                return available
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .nestedScroll(nestedScroll)
            // Grow upwards: shift the top up and make the sheet taller by the same amount.
            .offset { IntOffset(0, -up.roundToInt()) }
            .layout { measurable, constraints ->
                val h = constraints.maxHeight + up.roundToInt()
                val p = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                layout(p.width, p.height) { p.place(0, 0) }
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStarted = { settle?.cancel() }, // grabbing mid-animation takes over smoothly
                onDragStopped = { velocity -> settleTo(velocity) }
            ),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), // same radius as the nav bar
        color = MaterialTheme.colorScheme.surfaceContainerLowest // white in the light scheme
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = bottomPadding + 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeMainBottomSheetPreview() {
    CaloriesTheme(dynamicColor = false) {
        Box(Modifier.fillMaxSize()) {
            HomeMainBottomSheet(modifier = Modifier.align(Alignment.BottomCenter)) {
                Text("Sheet content", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
