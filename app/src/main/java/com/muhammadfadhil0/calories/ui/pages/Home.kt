package com.muhammadfadhil0.calories.ui.pages

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import java.util.Calendar
import androidx.compose.runtime.produceState
import com.muhammadfadhil0.calories.data.MEAL_TYPES
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.entriesBetween
import com.muhammadfadhil0.calories.data.onTargetStreak
import com.muhammadfadhil0.calories.data.startOfDay
import com.muhammadfadhil0.calories.data.loadThumbnail
import com.muhammadfadhil0.calories.data.tubuh.rememberGoals
import com.muhammadfadhil0.calories.data.tubuh.TubuhRepository
import com.muhammadfadhil0.calories.data.tubuh.logWeight
import com.muhammadfadhil0.calories.data.tubuh.plainKg
import com.muhammadfadhil0.calories.data.tubuh.rememberWeightEntries
import com.muhammadfadhil0.calories.data.tubuh.weighInDue
import com.muhammadfadhil0.calories.ui.components.DecimalSheet
import com.muhammadfadhil0.calories.ui.components.WeightCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.ui.components.CalorieBarChart
import com.muhammadfadhil0.calories.ui.components.CalorieSummary
import com.muhammadfadhil0.calories.ui.components.DayCalories
import com.muhammadfadhil0.calories.ui.components.HomeMainBottomSheet
import com.muhammadfadhil0.calories.ui.components.Meal
import com.muhammadfadhil0.calories.ui.components.Food
import com.muhammadfadhil0.calories.ui.components.MealDetailSheet
import com.muhammadfadhil0.calories.ui.components.MealList
import com.muhammadfadhil0.calories.ui.components.LoadingFade
import com.muhammadfadhil0.calories.ui.components.LocalTour
import com.muhammadfadhil0.calories.ui.components.TourStep
import com.muhammadfadhil0.calories.ui.components.tourTarget
import com.muhammadfadhil0.calories.ui.components.WeekStatCards
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import com.muhammadfadhil0.calories.ui.components.DateStrip
import com.muhammadfadhil0.calories.ui.components.dateStripRange
import com.muhammadfadhil0.calories.ui.components.TODAY_CARD_INDEX
import com.muhammadfadhil0.calories.ui.components.todayMillis
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

private const val DATE_SETTLE_MS = 1000L

@Composable
fun Home(
    name: String,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
    onOpenAnalysis: (dayStart: Long) -> Unit = {},
    onEditMeal: (entryId: Long) -> Unit = {}
) {
    var selectedDate by rememberSaveable { mutableLongStateOf(todayMillis()) }
    // Data follows the strip only once it rests on a day, so swiping past many days doesn't load each one.
    var loadedDate by rememberSaveable { mutableLongStateOf(selectedDate) }
    LaunchedEffect(selectedDate) {
        if (selectedDate != loadedDate) {
            delay(DATE_SETTLE_MS)
            loadedDate = selectedDate
        }
    }
    val loadedMeals = mealsFor(loadedDate)
    // Loader while waiting, rather than the previous day's numbers under the new date.
    val meals = loadedMeals.takeIf { selectedDate == loadedDate }
    // Saveable ids, so the meal sheet survives Home leaving the screen while its meal is edited.
    var openEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var reopenEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Home is composed afresh when the Edit page closes: bring back the sheet it was opened from.
    LaunchedEffect(Unit) {
        if (reopenEntryId != null) { openEntryId = reopenEntryId; reopenEntryId = null }
    }
    // Looked up in the live list, so a reopened sheet shows the saved changes.
    val openEntry = meals?.firstNotNullOfOrNull { meal -> meal.items.firstNotNullOfOrNull { it.entry?.takeIf { e -> e.id == openEntryId } } }
    openEntry?.let { entry ->
        MealDetailSheet(
            entry,
            onDismiss = { openEntryId = null },
            // Closed while the Edit page is open, else it would float over it during the transition.
            onEdit = { reopenEntryId = entry.id; openEntryId = null; onEditMeal(entry.id) }
        )
    }
    val dateListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val tour = LocalTour.current
    val goals = rememberGoals()
    val context = LocalContext.current
    val tubuh = remember { TubuhRepository(context) }
    val weightEntries = rememberWeightEntries()
    var loggingWeight by rememberSaveable { mutableStateOf(false) }
    if (loggingWeight) {
        DecimalSheet(
            title = stringResource(R.string.home_log_weight),
            value = weightEntries?.lastOrNull()?.let { plainKg(it.weightKg) } ?: tubuh.weight,
            unit = "kg",
            onSave = { scope.launch { logWeight(context, it.toDouble()) } },
            onDismiss = { loggingWeight = false },
            hint = stringResource(R.string.home_log_weight_hint)
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        Spacer(modifier = Modifier.height(16.dp))
        Column(
            modifier = Modifier.dateSwipe(dateListState),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val (stripStart, stripEnd) = remember { dateStripRange() }
            val stripEntries = entriesBetween(stripStart, stripEnd)
            val loggedDays = remember(stripEntries) { stripEntries.orEmpty().mapTo(HashSet()) { startOfDay(it.eatenAt) } }
            Box {
                DateStrip(
                    selectedDate = selectedDate,
                    onDateSelected = { selectedDate = it },
                    listState = dateListState,
                    loggedDays = loggedDays
                )
                // Spotlight on the row of cards, without the space the strip keeps below for its arc.
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(88.dp)
                        .tourTarget(tour, TourStep.Date)
                )
            }

            // Summary is laid out from the start (0 kcal, hidden) so the header doesn't jump when the number arrives.
            LoadingFade(loaded = meals != null) {
                CalorieSummary(
                    consumed = meals?.sumOf { meal -> meal.items.sumOf { it.kcal } } ?: 0,
                    goal = goals.kcal,
                    modifier = Modifier.padding(horizontal = 8.dp).tourTarget(tour, TourStep.Calories),
                    countUp = true,
                    // The arrows turn the strip one card; it then reports the new day, as a swipe does.
                    onPrevious = { scope.launch { dateListState.animateScrollToItem(cardIndexOf(selectedDate) - 1) } },
                    onNext = { scope.launch { dateListState.animateScrollToItem(cardIndexOf(selectedDate) + 1) } },
                    previousEnabled = selectedDate > stripStart,
                    nextEnabled = addDays(selectedDate, 1) < stripEnd
                )
            }

            if (selectedDate != todayMillis()) {
                Button(
                    onClick = {
                        selectedDate = todayMillis()
                        loadedDate = selectedDate // a tap, no need to wait
                        scope.launch { dateListState.scrollToItem(TODAY_CARD_INDEX) }
                    },
                    shape = CircleShape
                ) {
                    Text(stringResource(R.string.home_back_to_today))
                }
            }
        }

        // Gap pushes the collapsed sheet lower; maxExpand grows by the same amount so the open height is unchanged.
        val sheetGap = 40.dp
        Spacer(modifier = Modifier.height(sheetGap))

        HomeMainBottomSheet(
            // The whole visible sheet, down to the screen bottom; the hint fits above it.
            modifier = Modifier.weight(1f).tourTarget(tour, TourStep.Glance),
            bottomPadding = bottomPadding,
            maxExpand = 200.dp + sheetGap
        ) {
            val days = lastSevenDays()
            val streak = onTargetStreak(todayMillis(), goals.kcal)
            // Loader sits where the chart will be (top of the sheet), not in the middle of the tall content.
            LoadingFade(
                loaded = days != null && meals != null && streak != null,
                loaderAlignment = Alignment.TopCenter,
                loaderModifier = Modifier.padding(top = 96.dp)
            ) {
                if (days == null || meals == null || streak == null) {
                    Spacer(Modifier.fillMaxWidth().height(240.dp))
                    return@LoadingFade
                }
                Column {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                    ) {
                        CalorieBarChart(days = days, goal = goals.kcal, modifier = Modifier.padding(16.dp))
                    }

                    Spacer(Modifier.height(12.dp))
                    WeekStatCards(
                        days = days,
                        goal = goals.kcal,
                        // Same day as the kcal summary above, not a weekly average.
                        protein = meals.sumOf { meal -> meal.items.sumOf { it.entry?.proteinG ?: 0 } },
                        proteinGoal = goals.proteinG,
                        streak = streak
                    )

                    weightEntries?.let { entries ->
                        Spacer(Modifier.height(12.dp))
                        WeightCard(
                            entries = entries,
                            targetKg = tubuh.targetWeight.toDoubleOrNull()?.takeIf { it > 0 },
                            due = weighInDue(entries.lastOrNull()?.measuredAt),
                            onLog = { loggingWeight = true }
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = { onOpenAnalysis(selectedDate) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape
                    ) {
                        Text(stringResource(R.string.home_open_analysis))
                    }

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(16.dp))

                    MealList(meals = meals, onFoodClick = { openEntryId = it.entry?.id })
                }
            }
        }
    }
}

/** Index of [day]'s card in the date strip; day lengths vary with DST, hence the rounding. */
private fun cardIndexOf(day: Long): Int =
    TODAY_CARD_INDEX + ((day - todayMillis()) / 86_400_000.0).roundToInt()

/** Swiping the header drags the date strip exactly like the strip itself, then snaps to the nearest day. */
@Composable
private fun Modifier.dateSwipe(listState: LazyListState): Modifier {
    val scope = rememberCoroutineScope()
    var snap by remember { mutableStateOf<Job?>(null) }
    return pointerInput(listState) {
        detectHorizontalDragGestures(
            onDragStart = { snap?.cancel() },
            onDragEnd = {
                val nearest = listState.layoutInfo.visibleItemsInfo.minByOrNull { abs(it.offset) }?.index
                if (nearest != null) snap = scope.launch { listState.animateScrollToItem(nearest) }
            }
        ) { change, dragAmount ->
            change.consume()
            listState.dispatchRawDelta(-dragAmount) // finger right = earlier day, same as the strip
        }
    }
}

/** Saved scans for the day starting at [dayStart], grouped into the fixed meal order. Photos decode off the main thread. */
@Composable
private fun mealsFor(dayStart: Long): List<Meal>? {
    val context = LocalContext.current
    val entries = entriesBetween(dayStart, addDays(dayStart, 1))
    // Null (loading) until entries and their thumbnails are ready.
    val meals by produceState<List<Meal>?>(null, entries) {
        if (entries == null) return@produceState
        value = withContext(Dispatchers.IO) {
            MEAL_TYPES.map { type ->
                Meal(type, entries.filter { it.mealType == type }.map { Food(it.name, it.kcal, loadThumbnail(context, it), it) })
            }
        }
    }
    return meals
}

/** Daily totals for the last 7 days ending today; label is the day of month. */
@Composable
private fun lastSevenDays(): List<DayCalories>? {
    val today = todayMillis()
    val starts = (-6..0).map { addDays(today, it) }
    val entries = entriesBetween(starts.first(), addDays(today, 1))
    return remember(entries) {
        entries ?: return@remember null
        starts.map { start ->
            val end = addDays(start, 1)
            val dayEntries = entries.filter { it.eatenAt in start until end }
            DayCalories(
                Calendar.getInstance().apply { timeInMillis = start }.get(Calendar.DAY_OF_MONTH).toString(),
                dayEntries.sumOf { it.kcal },
                dayEntries.sumOf { it.proteinG }
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    CaloriesTheme(dynamicColor = false) {
        Home("Android")
    }
}
