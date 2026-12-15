package com.muhammadfadhil0.calories.ui.pages

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.muhammadfadhil0.calories.ui.components.mealTypeLabel
import com.muhammadfadhil0.calories.data.Tip
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.AnalysisRange
import com.muhammadfadhil0.calories.data.DayTotal
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.PeriodSummary
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.ai.AiException
import com.muhammadfadhil0.calories.data.ai.AiSettings
import com.muhammadfadhil0.calories.data.ai.InsightInput
import com.muhammadfadhil0.calories.data.ai.aiTargetLabel
import com.muhammadfadhil0.calories.data.ai.generateInsight
import com.muhammadfadhil0.calories.data.ai.insightDataHash
import com.muhammadfadhil0.calories.data.tampilan.isIndonesian
import com.muhammadfadhil0.calories.data.ai.periodKey
import com.muhammadfadhil0.calories.data.ai.rememberBodyProfile
import com.muhammadfadhil0.calories.data.ai.savedInsight
import com.muhammadfadhil0.calories.data.entriesBetween
import com.muhammadfadhil0.calories.data.loadThumbnail
import com.muhammadfadhil0.calories.data.periodBounds
import com.muhammadfadhil0.calories.data.recommendationsFor
import com.muhammadfadhil0.calories.data.recommendationsForPeriod
import com.muhammadfadhil0.calories.data.shiftPeriod
import com.muhammadfadhil0.calories.data.summarize
import com.muhammadfadhil0.calories.data.tubuh.Goals
import com.muhammadfadhil0.calories.data.tubuh.rememberGoals
import com.muhammadfadhil0.calories.ui.components.AiInsightSheet
import com.muhammadfadhil0.calories.ui.components.LocalAuth
import com.muhammadfadhil0.calories.ui.components.AiInsightSheetState
import com.muhammadfadhil0.calories.ui.components.CalorieBarChart
import com.muhammadfadhil0.calories.ui.components.WeightProgress
import com.muhammadfadhil0.calories.data.tubuh.TubuhRepository
import com.muhammadfadhil0.calories.data.tubuh.rememberWeightEntries
import com.muhammadfadhil0.calories.ui.components.CalorieSummary
import com.muhammadfadhil0.calories.ui.components.DayCalories
import com.muhammadfadhil0.calories.ui.components.LoadingFade
import com.muhammadfadhil0.calories.ui.components.StatCard
import com.muhammadfadhil0.calories.ui.components.todayMillis
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Analysis(
    dayStart: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialRange: AnalysisRange = AnalysisRange.Day
) {
    var range by rememberSaveable { mutableStateOf(initialRange) }
    var anchor by rememberSaveable { mutableLongStateOf(dayStart) }
    val (start, end) = remember(range, anchor) { periodBounds(range, anchor) }
    // Null on every range or period change, so the loader shows instead of the old period's numbers.
    val entries = entriesBetween(start, end, keepPrevious = false)
    val today = todayMillis()
    val goals = rememberGoals()
    val body = rememberBodyProfile()
    val context = LocalContext.current
    val resources = LocalResources.current
    // The page's scope, not the sheet's: closing the sheet mid-request still saves the answer.
    val scope = rememberCoroutineScope()

    val key = periodKey(range, start)
    val saved = savedInsight(key)
    var showInsight by remember { mutableStateOf(false) }
    val auth = LocalAuth.current
    // Consent, Loading, Error or a fresh Result for this period; null shows the saved answer.
    var phase by remember(key) { mutableStateOf<AiInsightSheetState?>(null) }
    val input = remember(entries, range, start, end, today, goals, body) {
        entries?.let { InsightInput(range, start, end, today, it, goals, body) }
    }
    val currentHash = remember(input) { input?.let { insightDataHash(it, isIndonesian(context)) } }

    fun generate() {
        val request = input ?: return
        phase = AiInsightSheetState.Loading
        scope.launch {
            phase = try {
                AiInsightSheetState.Result(generateInsight(context, request), isStale = false)
            } catch (e: AiException) {
                AiInsightSheetState.Error(e.message.orEmpty())
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                AiInsightSheetState.Error(resources.getString(R.string.error_generic))
            }
        }
    }

    if (showInsight) {
        AiInsightSheet(
            state = phase
                ?: saved?.let { AiInsightSheetState.Result(it, isStale = it.dataHash != currentHash) }
                ?: AiInsightSheetState.Consent,
            periodWord = periodWord(range),
            aiTarget = remember { aiTargetLabel(context) },
            onAllow = { dontAskAgain ->
                if (dontAskAgain) AiSettings(context).skipInsightConsent = true
                generate()
            },
            onRegenerate = ::generate,
            onDismiss = {
                showInsight = false
                if (phase == AiInsightSheetState.Consent) phase = null
            }
        )
    }

    AnalysisLayout(
        range = range,
        start = start,
        end = end,
        today = today,
        entries = entries,
        goals = goals,
        hasSavedInsight = saved != null,
        onBack = onBack,
        onRangeChange = { range = it },
        onShift = { anchor = shiftPeriod(range, anchor, it) },
        onOpenDay = { range = AnalysisRange.Day; anchor = it },
        onInsightClick = {
            // A guest is asked to sign in (and pick a plan) first; the sheet opens once that is done.
            auth.requestAi {
                showInsight = true
                when {
                    phase == AiInsightSheetState.Loading -> Unit // still running: reopen on the loader
                    saved != null -> phase = null
                    AiSettings(context).skipInsightConsent -> generate()
                    else -> phase = AiInsightSheetState.Consent
                }
            }
        },
        modifier = modifier
    )
}

/** Stateless page body, so previews can show every range without the database. */
@Composable
private fun AnalysisLayout(
    range: AnalysisRange,
    start: Long,
    end: Long,
    today: Long,
    entries: List<FoodEntry>?,
    goals: Goals,
    hasSavedInsight: Boolean,
    onBack: () -> Unit,
    onRangeChange: (AnalysisRange) -> Unit,
    onShift: (Int) -> Unit,
    onOpenDay: (Long) -> Unit,
    onInsightClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Outside the scroll so the range switch stays reachable on a long month.
        Header(
            range = range,
            label = periodLabel(range, start, end, today),
            canGoForward = end <= today,
            onBack = onBack,
            onRangeChange = onRangeChange,
            onShift = onShift
        )
        LoadingFade(loaded = entries != null, modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                entries == null -> Spacer(Modifier.fillMaxSize())
                range == AnalysisRange.Day -> DayContent(entries, goals.kcal)
                else -> PeriodContent(range, entries, start, end, today, goals, onOpenDay)
            }
        }
        // Sticky under the scroll, so it never covers the last card.
        Button(
            onClick = onInsightClick,
            enabled = !entries.isNullOrEmpty(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            shape = CircleShape
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_spark),
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize)
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(
                when {
                    entries?.isEmpty() == true -> stringResource(R.string.analysis_ai_log_first)
                    hasSavedInsight -> stringResource(R.string.analysis_ai_view)
                    else -> stringResource(R.string.analysis_ai_get)
                }
            )
        }
    }
}

@Composable
private fun Header(
    range: AnalysisRange,
    label: String,
    canGoForward: Boolean,
    onBack: () -> Unit,
    onRangeChange: (AnalysisRange) -> Unit,
    onShift: (Int) -> Unit
) {
    Column(
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.common_back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.analysis_title),
                modifier = Modifier.padding(start = 10.dp),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            AnalysisRange.entries.forEachIndexed { i, r ->
                SegmentedButton(
                    selected = r == range,
                    onClick = { onRangeChange(r) },
                    shape = SegmentedButtonDefaults.itemShape(i, AnalysisRange.entries.size),
                    label = { Text(rangeLabel(r)) }
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onShift(-1) }) {
                Icon(painter = painterResource(R.drawable.ic_chevron_left), contentDescription = stringResource(R.string.common_previous))
            }
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            // No future periods: nothing can be logged there yet.
            IconButton(onClick = { onShift(1) }, enabled = canGoForward) {
                Icon(painter = painterResource(R.drawable.ic_chevron_right), contentDescription = stringResource(R.string.common_next))
            }
        }
    }
}

private fun format(pattern: String, millis: Long) = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))

@Composable
private fun rangeLabel(range: AnalysisRange): String = stringResource(
    when (range) {
        AnalysisRange.Day -> R.string.analysis_range_day
        AnalysisRange.Week -> R.string.analysis_range_week
        AnalysisRange.Month -> R.string.analysis_range_month
    }
)

/** "day", "week" or "month" in the current language, for sentences in the AI sheet. */
@Composable
private fun periodWord(range: AnalysisRange): String = stringResource(
    when (range) {
        AnalysisRange.Day -> R.string.analysis_word_day
        AnalysisRange.Week -> R.string.analysis_word_week
        AnalysisRange.Month -> R.string.analysis_word_month
    }
)

@Composable
private fun periodLabel(range: AnalysisRange, start: Long, end: Long, today: Long): String = when (range) {
    AnalysisRange.Day -> if (start == today) stringResource(R.string.common_today) else format("EEE, d MMM yyyy", start)
    AnalysisRange.Week -> {
        val last = addDays(end, -1)
        val first = if (format("MM", start) == format("MM", last)) format("d", start) else format("d MMM", start)
        val dates = "$first – ${format("d MMM yyyy", last)}"
        if (today in start until end) stringResource(R.string.analysis_this_week, dates) else dates
    }
    AnalysisRange.Month -> format("MMMM yyyy", start)
}

// ---------- Day ----------

@Composable
private fun DayContent(entries: List<FoodEntry>, goal: Int) {
    val recommendations = remember(entries, goal) { recommendationsFor(entries, goal) }
    val context = LocalContext.current
    // Photos decode off the main thread; rows show the camera placeholder until then.
    val thumbnails by produceState(emptyMap<Long, ImageBitmap?>(), entries) {
        value = withContext(Dispatchers.IO) { entries.associate { it.id to loadThumbnail(context, it) } }
    }

    ScrollColumn {
        CalorieSummary(consumed = entries.sumOf { it.kcal }, goal = goal)
        SectionCard {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                MacroStat(stringResource(R.string.macro_protein), entries.sumOf { it.proteinG })
                MacroStat(stringResource(R.string.macro_carbs), entries.sumOf { it.carbsG })
                MacroStat(stringResource(R.string.macro_fat), entries.sumOf { it.fatG })
            }
        }

        SectionTitle(stringResource(R.string.analysis_food_log))
        SectionCard {
            if (entries.isEmpty()) EmptyText(stringResource(R.string.meal_no_food_logged))
            entries.forEachIndexed { i, entry ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LogRow(entry, thumbnails[entry.id])
            }
        }

        WeightSection()

        SectionTitle(stringResource(R.string.analysis_recommendations))
        SectionCard {
            recommendations.forEach { RecommendationRow(it) }
        }
    }
}

// ---------- Week / Month ----------

@Composable
private fun PeriodContent(
    range: AnalysisRange,
    entries: List<FoodEntry>,
    start: Long,
    end: Long,
    today: Long,
    goals: Goals,
    onOpenDay: (Long) -> Unit
) {
    val summary = remember(entries, start, end, today, goals.kcal) { summarize(entries, start, end, today, goals.kcal) }
    val recommendations = remember(summary, goals) { recommendationsForPeriod(summary, goals.kcal, goals.proteinG) }
    val chartDays = remember(summary, range) {
        summary.days.map { DayCalories(format(if (range == AnalysisRange.Week) "EEE" else "d", it.dayStart), it.kcal) }
    }
    // Start on today's bar in the current period; future bars are empty.
    val initialBar = summary.days.indexOfFirst { it.dayStart == today }.takeIf { it >= 0 } ?: summary.days.lastIndex

    ScrollColumn {
        CalorieSummary(
            consumed = summary.avgKcal,
            goal = goals.kcal,
            unit = stringResource(R.string.unit_kcal_per_day),
            caption = averageCaption(summary, goals.kcal)
        )

        SectionCard {
            CalorieBarChart(
                days = chartDays,
                goal = goals.kcal,
                compact = range == AnalysisRange.Month,
                initialSelected = initialBar
            )
        }

        PeriodStats(summary, goals)

        SectionTitle(stringResource(R.string.analysis_avg_macros))
        SectionCard {
            val proteinKcal = summary.avgProteinG * 4
            val carbsKcal = summary.avgCarbsG * 4
            val fatKcal = summary.avgFatG * 9
            // Shares use macro energy, same as the recommendations, so they add up to 100%.
            val macroKcal = (proteinKcal + carbsKcal + fatKcal).coerceAtLeast(1)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                MacroStat(stringResource(R.string.macro_protein), summary.avgProteinG, share = proteinKcal * 100 / macroKcal)
                MacroStat(stringResource(R.string.macro_carbs), summary.avgCarbsG, share = carbsKcal * 100 / macroKcal)
                MacroStat(stringResource(R.string.macro_fat), summary.avgFatG, share = fatKcal * 100 / macroKcal)
            }
        }

        SectionTitle(stringResource(R.string.analysis_kcal_by_meal))
        SectionCard {
            if (summary.kcalByMealType.isEmpty()) EmptyText(stringResource(R.string.meal_no_food_logged))
            summary.kcalByMealType.forEach { (type, kcal) ->
                MealShareRow(type, kcal, percent = kcal * 100 / summary.totalKcal.coerceAtLeast(1))
            }
        }

        val highest = summary.highest
        val lowest = summary.lowest
        if (highest != null) {
            SectionTitle(stringResource(R.string.analysis_highlights))
            SectionCard {
                HighlightRow(stringResource(R.string.analysis_highest_day), highest, onOpenDay)
                if (lowest != null && summary.loggedDays > 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    HighlightRow(stringResource(R.string.analysis_lowest_day), lowest, onOpenDay)
                }
            }
        }

        WeightSection()

        SectionTitle(stringResource(R.string.analysis_recommendations))
        SectionCard {
            recommendations.forEach { RecommendationRow(it) }
        }
    }
}

@Composable
private fun averageCaption(summary: PeriodSummary, goal: Int): String {
    if (summary.loggedDays == 0) return stringResource(R.string.analysis_no_days)
    val diff = summary.avgKcal - goal
    val vsGoal = when {
        diff > 0 -> stringResource(R.string.analysis_over_goal, diff)
        diff < 0 -> stringResource(R.string.analysis_under_goal, -diff)
        else -> stringResource(R.string.analysis_on_goal)
    }
    return stringResource(R.string.analysis_days_logged, vsGoal, summary.loggedDays, summary.elapsedDays)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PeriodStats(summary: PeriodSummary, goals: Goals) {
    val kcalFormat = remember { NumberFormat.getIntegerInstance() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // IntrinsicSize.Min + StatCard's fillMaxHeight keeps each pair the same height.
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(stringResource(R.string.analysis_on_target), "${summary.onTargetDays}", stringResource(R.string.analysis_of_days, summary.loggedDays), Modifier.weight(1f)) {
                CardFooter(stringResource(R.string.analysis_within_kcal, goals.kcal))
            }
            StatCard(stringResource(R.string.analysis_over_goal_title), "${summary.overDays}", stringResource(R.string.analysis_days), Modifier.weight(1f)) {
                CardFooter(
                    text = if (summary.overDays == 0) stringResource(R.string.analysis_none_nice) else stringResource(R.string.analysis_above_kcal, goals.kcal),
                    isWarning = summary.overDays > 0
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(stringResource(R.string.analysis_total), kcalFormat.format(summary.totalKcal), "kcal", Modifier.weight(1f)) {
                CardFooter(pluralStringResource(R.plurals.analysis_across_days, summary.loggedDays, summary.loggedDays))
            }
            StatCard(stringResource(R.string.analysis_avg_protein), "${summary.avgProteinG}", stringResource(R.string.unit_g_per_day), Modifier.weight(1f)) {
                LinearWavyProgressIndicator(
                    progress = { (summary.avgProteinG / goals.proteinG.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    stopSize = 0.dp
                )
                Spacer(Modifier.height(8.dp))
                CardFooter(stringResource(R.string.analysis_goal_g, goals.proteinG))
            }
        }
    }
}

@Composable
private fun CardFooter(text: String, isWarning: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun MealShareRow(type: String, kcal: Int, percent: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = mealTypeLabel(type),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$kcal kcal · $percent%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { percent / 100f },
            modifier = Modifier.fillMaxWidth(),
            drawStopIndicator = {}
        )
    }
}

/** Tapping opens that day in the Day range. */
@Composable
private fun HighlightRow(label: String, day: DayTotal, onOpenDay: (Long) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onOpenDay(day.dayStart) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = format("EEE, d MMM", day.dayStart),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(text = "${day.kcal} kcal", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------- Shared ----------

/** All-time weight trend (not limited to the selected period): one weigh-in a week is too sparse to slice. */
@Composable
private fun WeightSection() {
    val context = LocalContext.current
    val entries = rememberWeightEntries() ?: return
    val tubuh = remember { TubuhRepository(context) }
    SectionTitle(stringResource(R.string.analysis_weight_progress))
    // Draws its own cards (stats, change, chart).
    WeightProgress(
        entries = entries,
        targetKg = tubuh.targetWeight.toDoubleOrNull()?.takeIf { it > 0 },
        paceKgPerWeek = tubuh.pace
    )
}

@Composable
private fun ScrollColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

// Same look as the chart card in Home.
@Composable
private fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun EmptyText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** [share] is the % of macro energy, shown for period averages. */
@Composable
private fun MacroStat(label: String, grams: Int, share: Int? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = "$grams g", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = if (share == null) label else "$label · $share%",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LogRow(entry: FoodEntry, photo: ImageBitmap?) {
    val time = remember(entry.eatenAt) { format("HH:mm", entry.eatenAt) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Same thumbnail style as FoodRow in MealList.
        Surface(
            modifier = Modifier.size(56.dp),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            if (photo != null) {
                Image(bitmap = photo, contentDescription = entry.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(R.drawable.ic_photo_camera),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = entry.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "$time · ${mealTypeLabel(entry.mealType)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(text = "${entry.kcal} kcal", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RecommendationRow(tip: Tip) {
    val text = stringResource(tip.res, *tip.args.toTypedArray())
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// ---------- Previews ----------

private const val HOUR = 60 * 60 * 1000L

/** Three meals a day for the last [days] days; heavier every 3rd day so some go over goal. */
private fun sampleEntries(today: Long, days: Int): List<FoodEntry> = (0 until days).flatMap { back ->
    val day = addDays(today, -back)
    val extra = if (back % 3 == 0) 600 else 0
    listOf(
        FoodEntry(back * 3L + 1, day + 8 * HOUR, "Breakfast", "Oatmeal with banana", 405, 12, 70, 8, ""),
        FoodEntry(back * 3L + 2, day + 12 * HOUR, "Lunch", "Fried rice with egg", 520 + extra, 18, 68, 19, ""),
        FoodEntry(back * 3L + 3, day + 19 * HOUR, "Dinner", "Grilled chicken", 610, 45, 40, 22, "")
    )
}

@Composable
private fun AnalysisPreviewFor(range: AnalysisRange) {
    val today = todayMillis()
    val (start, end) = periodBounds(range, today)
    CaloriesTheme(dynamicColor = false) {
        AnalysisLayout(
            range = range,
            start = start,
            end = end,
            today = today,
            entries = sampleEntries(today, 31).filter { it.eatenAt in start until end },
            goals = Goals(2000, 95),
            hasSavedInsight = false,
            onBack = {},
            onRangeChange = {},
            onShift = {},
            onOpenDay = {},
            onInsightClick = {}
        )
    }
}

@Preview(showBackground = true, heightDp = 1400)
@Composable
private fun AnalysisDayPreview() = AnalysisPreviewFor(AnalysisRange.Day)

@Preview(showBackground = true, heightDp = 1800)
@Composable
private fun AnalysisWeekPreview() = AnalysisPreviewFor(AnalysisRange.Week)

@Preview(showBackground = true, heightDp = 1800)
@Composable
private fun AnalysisMonthPreview() = AnalysisPreviewFor(AnalysisRange.Month)
