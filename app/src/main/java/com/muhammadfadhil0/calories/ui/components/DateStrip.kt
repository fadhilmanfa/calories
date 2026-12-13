package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import android.view.SoundEffectConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Start-of-day millis for today. */
fun todayMillis(): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

private const val PAST_DAYS = 29
private const val FUTURE_DAYS = 7

/** Days shown by [DateStrip] as [start, end) start-of-day millis, for querying which of them have entries. */
fun dateStripRange(today: Long = todayMillis()): Pair<Long, Long> = Calendar.getInstance().run {
    timeInMillis = today
    add(Calendar.DAY_OF_YEAR, -PAST_DAYS)
    val start = timeInMillis
    add(Calendar.DAY_OF_YEAR, PAST_DAYS + 1 + FUTURE_DAYS)
    start to timeInMillis
}

/** Index of today's card in [DateStrip]; lets callers scroll the shared [LazyListState] back to today. */
const val TODAY_CARD_INDEX = PAST_DAYS

private const val MIN_SCALE = 0.6f
private val CARD_WIDTH = 60.dp
private val CARD_GAP = 8.dp
private val ARC_DEPTH = 28.dp

// Uses Calendar because minSdk 24 has no java.time without desugaring.
@Composable
fun DateStrip(
    selectedDate: Long,
    onDateSelected: (Long) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    // Start-of-day millis of days with logged food; their cards get a dot under the date.
    loggedDays: Set<Long> = emptySet()
) {
    // Oldest first; today sits at index PAST_DAYS, followed by FUTURE_DAYS upcoming days.
    val days = remember {
        val today = todayMillis()
        List(PAST_DAYS + 1 + FUTURE_DAYS) { i ->
            Calendar.getInstance().apply {
                timeInMillis = today
                add(Calendar.DAY_OF_YEAR, i - PAST_DAYS)
            }.timeInMillis
        }
    }
    val weekday = remember { SimpleDateFormat("EEE", Locale.getDefault()) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val stepPx = with(LocalDensity.current) { (CARD_WIDTH + CARD_GAP).toPx() }
    val currentSelected by rememberUpdatedState(selectedDate)
    val currentOnSelected by rememberUpdatedState(onDateSelected)
    // The highlight follows whichever card is in the centre on every frame, even mid-scroll.
    // Side padding puts content offset 0 at the centre.
    val centred by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset) }?.index }
    }

    // Like an old radio dial: turn one notch at a time with a tick, then stop with a small clunk.
    fun dialTo(index: Int) = scope.launch {
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            ?: return@launch listState.animateScrollToItem(index)
        // Side padding puts content offset 0 at the centre, so the offset is the distance to centre.
        val distance = item.offset.toFloat()
        val steps = (abs(distance) / stepPx).roundToInt().coerceAtLeast(1)
        val stepMs = (480 / steps).coerceIn(45, 110) // long jumps tick faster
        listState.scroll {
            repeat(steps) { s ->
                var prev = 0f
                animate(
                    initialValue = 0f,
                    targetValue = distance / steps,
                    animationSpec = if (s == steps - 1) spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)
                    else tween(stepMs, easing = FastOutSlowInEasing)
                ) { v, _ -> scrollBy(v - prev); prev = v }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Side padding lets the first and last card reach the centre.
        val sidePadding = (maxWidth - CARD_WIDTH) / 2

        LaunchedEffect(Unit) {
            listState.scrollToItem(days.indexOf(currentSelected).takeIf { it >= 0 } ?: PAST_DAYS)
            // Each card passing the centre is a dial notch: tick and report it as the selected day.
            snapshotFlow { centred }.filterNotNull().collect { i ->
                if (days[i] != currentSelected) {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    view.playSoundEffect(SoundEffectConstants.CLICK) // system tick, silent when touch sounds are off
                    currentOnSelected(days[i])
                }
            }
        }

        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            flingBehavior = rememberSnapFlingBehavior(listState, SnapPosition.Center),
            // Bottom padding leaves room for the cards that drop along the arc.
            contentPadding = PaddingValues(start = sidePadding, end = sidePadding, bottom = ARC_DEPTH),
            horizontalArrangement = Arrangement.spacedBy(CARD_GAP)
        ) {
            itemsIndexed(days, key = { _, day -> day }) { index, day ->
                val selected = index == centred
                val isToday = index == TODAY_CARD_INDEX
                Card(
                    onClick = { dialTo(index) },
                    modifier = Modifier
                        .width(CARD_WIDTH)
                        .height(80.dp)
                        .graphicsLayer {
                            // Elliptical arc: centre card stays high and full size, cards near the edges sink and shrink.
                            val info = listState.layoutInfo
                            val item = info.visibleItemsInfo.firstOrNull { it.key == day }
                                ?: return@graphicsLayer
                            val half = (info.viewportEndOffset - info.viewportStartOffset) / 2f
                            val centre = info.viewportStartOffset + half
                            val t = ((item.offset + item.size / 2f - centre) / half).coerceIn(-1f, 1f)
                            val ellipse = sqrt(1f - t * t)
                            translationY = ARC_DEPTH.toPx() * (1f - ellipse)
                            scaleX = MIN_SCALE + (1f - MIN_SCALE) * ellipse
                            scaleY = scaleX
                            // Pull cards inward by the integral of the scale curve so gaps shrink with the cards.
                            val packed = half * (MIN_SCALE * t +
                                (1f - MIN_SCALE) * 0.5f * (t * ellipse + asin(t)))
                            translationX = packed - t * half
                        },
                    shape = CircleShape,
                    // Today keeps a ring and primary text when another day is picked, so it's easy to find again.
                    border = if (isToday && !selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = when {
                            selected -> MaterialTheme.colorScheme.onPrimary
                            isToday -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (isToday) stringResource(R.string.common_today) else weekday.format(day),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                        Text(
                            text = Calendar.getInstance().apply { timeInMillis = day }
                                .get(Calendar.DAY_OF_MONTH).toString(),
                            style = MaterialTheme.typography.titleLarge
                        )
                        // Always laid out (transparent when empty) so dates line up across cards.
                        Box(
                            Modifier
                                .padding(top = 4.dp)
                                .size(6.dp)
                                .background(
                                    if (day in loggedDays) LocalContentColor.current else Color.Transparent,
                                    CircleShape
                                )
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DateStripPreview() {
    CaloriesTheme(dynamicColor = false) {
        DateStrip(
            selectedDate = todayMillis(),
            onDateSelected = {},
            loggedDays = setOf(todayMillis(), addDays(todayMillis(), -2))
        )
    }
}
