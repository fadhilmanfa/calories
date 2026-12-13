package com.muhammadfadhil0.calories.ui.components

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tampilan.AppTour
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Spots the tour highlights, in order. [ScanItem] only exists once the Add menu is open. */
enum class TourStep(@StringRes val title: Int, @StringRes val body: Int) {
    Date(R.string.tour_date_title, R.string.tour_date_body),
    Calories(R.string.tour_calories_title, R.string.tour_calories_body),
    Glance(R.string.tour_glance_title, R.string.tour_glance_body),
    Add(R.string.tour_add_title, R.string.tour_add_body),
    ScanItem(R.string.tour_scan_title, R.string.tour_scan_body)
}

/** What screens need from the tour: mark their targets, and know which one is highlighted now. */
@Stable
class TourTargets internal constructor(
    val active: TourStep?,
    private val bounds: MutableMap<TourStep, Rect>
) {
    fun modifier(step: TourStep): Modifier = Modifier.onGloballyPositioned { bounds[step] = it.boundsInWindow() }
}

/** Null outside a tour host (previews, tests), so screens work without it. */
val LocalTour = compositionLocalOf<TourTargets?> { null }

/** Marks this element as the spotlight target for [step]; does nothing without a tour. */
fun Modifier.tourTarget(tour: TourTargets?, step: TourStep): Modifier =
    if (tour == null) this else then(tour.modifier(step))

private enum class TourStage { Intro, Spotlight, Tips, Scan, Done }

// Lets the white-to-Home fade finish before the intro sheet rises.
private const val INTRO_DELAY_MS = 1_200L
// The Add menu animates open; its Scan item must be in place before it is highlighted.
private const val MENU_OPEN_MS = 450L
// Gives the saved meal a moment on Home before the thank-you sheet covers it.
private const val DONE_DELAY_MS = 1_500L

/**
 * The first-run tour after Welcome: a must-answer intro sheet, spotlights on Home and the Add menu,
 * a practice scan, then a thank-you sheet. [onAddMenuChange] opens and closes the bottom bar's menu.
 */
@Composable
fun AppTourHost(onAddMenuChange: (Boolean) -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stage by rememberSaveable { mutableStateOf(if (AppTour.isPending(context)) TourStage.Intro else null) }
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    var ready by remember { mutableStateOf(false) }
    val bounds = remember { mutableStateMapOf<TourStep, Rect>() }
    val step = TourStep.entries[stepIndex].takeIf { stage == TourStage.Spotlight }
    val end: () -> Unit = {
        stage = null
        scope.launch { AppTour.finish(context) }
    }

    // A practice meal left by a tour cut short; the tour starting over saves a new one.
    LaunchedEffect(Unit) { if (stage == null || stage == TourStage.Intro) AppTour.cleanUpDemoMeal(context) }
    LaunchedEffect(stage, step) {
        ready = false
        when {
            stage == TourStage.Intro -> delay(INTRO_DELAY_MS)
            step == TourStep.ScanItem -> delay(MENU_OPEN_MS)
            stage == TourStage.Done -> delay(DONE_DELAY_MS)
        }
        ready = true
    }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTour provides TourTargets(step, bounds), content = content)
        val hole = step?.let { bounds[it] }
        AnimatedVisibility(visible = step != null && ready && hole != null, enter = fadeIn(), exit = fadeOut()) {
            // Keeps the last step on screen while fading out.
            val shown = remember { mutableStateOf(TourStep.Date) }
            if (step != null) shown.value = step
            val shownHole = bounds[shown.value] ?: return@AnimatedVisibility
            Spotlight(
                step = shown.value,
                hole = shownHole,
                onTargetTap = {
                    when (step) {
                        TourStep.Add -> { onAddMenuChange(true); stepIndex++ }
                        TourStep.ScanItem -> { onAddMenuChange(false); stage = TourStage.Tips }
                        null -> Unit
                        else -> stepIndex++
                    }
                }
            )
        }
    }
    // The tour can't be left halfway through a spotlight.
    BackHandler(enabled = step != null) {}

    when (stage) {
        TourStage.Intro -> if (ready) TourIntroSheet(onStart = { stepIndex = 0; stage = TourStage.Spotlight }, onLater = end)
        TourStage.Tips -> ScanTipsSheet(
            context = context,
            onContinue = { stage = TourStage.Scan },
            onDismiss = {},
            tour = true
        )
        TourStage.Scan -> ScanBottomSheet(onDismiss = { stage = TourStage.Done }, demo = true)
        TourStage.Done -> if (ready) TourDoneSheet(onClose = end)
        else -> Unit
    }
}

/**
 * Dims the whole screen except a rounded cut-out around [hole] (window coordinates), with the
 * step's text beside it. Only a tap inside the cut-out goes on; every other touch is swallowed.
 */
@Composable
private fun Spotlight(step: TourStep, hole: Rect, onTargetTap: () -> Unit) {
    val density = LocalDensity.current
    val pad = with(density) { 8.dp.toPx() }
    // Inverse surface, like a tooltip: the text colours below stay readable in light and dark theme.
    val scrim = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.9f)
    var origin by remember { mutableStateOf(Offset.Zero) }
    var screenHeight by remember { mutableIntStateOf(0) }
    var hintHeight by remember { mutableIntStateOf(0) }
    // The cut-out glides from one target to the next.
    val spec = tween<Float>(350)
    val left by animateFloatAsState(hole.left - pad, spec, label = "holeLeft")
    val top by animateFloatAsState(hole.top - pad, spec, label = "holeTop")
    val right by animateFloatAsState(hole.right + pad, spec, label = "holeRight")
    val bottom by animateFloatAsState(hole.bottom + pad, spec, label = "holeBottom")
    val cut = Rect(left - origin.x, top - origin.y, right - origin.x, bottom - origin.y)
    val currentCut by rememberUpdatedState(cut)
    val currentTap by rememberUpdatedState(onTargetTap)

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow(); screenHeight = it.size.height }
            .pointerInput(Unit) {
                detectTapGestures { if (currentCut.contains(it)) currentTap() }
            }
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                // Offscreen, so Clear punches through the scrim only, not the app below.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        ) {
            drawRect(scrim)
            drawRoundRect(
                color = Color.Transparent,
                topLeft = cut.topLeft,
                size = Size(cut.width, cut.height),
                cornerRadius = CornerRadius(minOf(24.dp.toPx(), cut.height / 2)),
                blendMode = BlendMode.Clear
            )
        }
        // Below the cut-out when there's room, otherwise above it.
        val gap = with(density) { 16.dp.toPx() }
        TourHint(
            step = step,
            modifier = Modifier
                .onSizeChanged { hintHeight = it.height }
                .offset {
                    val below = cut.bottom + gap
                    val y = if (below + hintHeight <= screenHeight) below else cut.top - gap - hintHeight
                    IntOffset(0, y.roundToInt())
                }
        )
    }
}

@Composable
private fun TourHint(step: TourStep, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(
            text = stringResource(step.title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.inverseOnSurface
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(step.body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.inverseOnSurface
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.tour_tap_to_continue),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.inversePrimary
        )
    }
}

@Preview
@Composable
private fun TourHintPreview() {
    CaloriesTheme(dynamicColor = false) {
        Box(Modifier.background(MaterialTheme.colorScheme.inverseSurface).padding(vertical = 16.dp)) { TourHint(TourStep.Date) }
    }
}
