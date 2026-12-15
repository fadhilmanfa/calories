package com.muhammadfadhil0.calories.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.LocalContext
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.startOfDay
import com.muhammadfadhil0.calories.data.startOfWeek
import com.muhammadfadhil0.calories.data.tampilan.localizedContext
import com.muhammadfadhil0.calories.data.tubuh.TubuhRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.format.TextStyle as DayStyle

/**
 * Bar heights (0..1 of the chart) for each day. The scale tops out a little above the goal, so a
 * day at the goal never fills its track, or at the tallest day when one goes further.
 */
internal fun weekScale(kcal: List<Int>, goal: Int): List<Float> {
    val top = maxOf(goal * 1.2f, (kcal.maxOrNull() ?: 0).toFloat(), 1f)
    return kcal.map { (it / top).coerceIn(0f, 1f) }
}

private data class WeekDay(val letter: String, val kcal: Int, val isToday: Boolean, val isFuture: Boolean)

/** Home-screen bar chart of this week's calories (Monday to Sunday); days over the goal turn red. */
class WeekWidget : GlanceAppWidget() {
    // Bar heights are in dp, so the composable needs the widget's real size.
    override val sizeMode: SizeMode = SizeMode.Exact
    // Picker previews have no real size, so render a few and let the launcher pick the closest.
    override val previewSizeMode: PreviewSizeMode = SizeMode.Responsive(setOf(DpSize(250.dp, 110.dp), DpSize(330.dp, 180.dp), DpSize(370.dp, 205.dp), DpSize(420.dp, 230.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext
        val today = startOfDay(System.currentTimeMillis())
        val monday = startOfWeek(today)
        val (kcal, goal) = withContext(Dispatchers.IO) {
            val dao = AppDatabase.get(app).foodDao()
            (0 until 7).map { val start = addDays(monday, it); dao.kcalBetween(start, addDays(start, 1)) } to
                TubuhRepository(app).dailyGoalKcal
        }
        val todayIndex = (0 until 7).indexOfFirst { addDays(monday, it) == today }
        // Below Android 13 the app's language isn't applied to a background context automatically.
        val (days, description) = weekDays(localizedContext(app), kcal, todayIndex)
        provideContent { WeekCard(days, weekScale(kcal, goal), goal, description) }
    }

    // Widget picker preview (Android 15+): a sample week up to Saturday, one day over the goal.
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val kcal = listOf(1650, 1820, 1590, 1700, 2150, 1240, 0)
        val (days, description) = weekDays(localizedContext(context.applicationContext), kcal, todayIndex = 5)
        provideContent { WeekCard(days, weekScale(kcal, 2000), 2000, description) }
    }
}

/** Monday-first days with localized letters, plus a spoken summary for screen readers. */
private fun weekDays(text: Context, kcal: List<Int>, todayIndex: Int): Pair<List<WeekDay>, String> {
    val locale = text.resources.configuration.locales[0]
    val days = kcal.mapIndexed { i, value ->
        WeekDay(
            letter = DayOfWeek.of(i + 1).getDisplayName(DayStyle.NARROW, locale),
            kcal = value,
            isToday = i == todayIndex,
            isFuture = i > todayIndex
        )
    }
    val description = text.getString(R.string.widget_week_label) + ": " +
        days.withIndex().joinToString { (i, day) -> "${DayOfWeek.of(i + 1).getDisplayName(DayStyle.SHORT, locale)} ${day.kcal}" } +
        " ${text.getString(R.string.widget_unit)}"
    return days to description
}

class WeekWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekWidget()
}

private val PAD = 16.dp
private val LABEL_GAP = 8.dp
private val LABEL_HEIGHT = 16.dp
private val BAR_GAP = 4.dp

@Composable
private fun WeekCard(days: List<WeekDay>, bars: List<Float>, goal: Int, description: String) {
    val size = LocalSize.current
    val cardHeight = if (size.height.value > 0f) size.height else 180.dp
    val chartHeight = (cardHeight - PAD * 2 - LABEL_GAP - LABEL_HEIGHT).coerceAtLeast(8.dp)

    Column(
        modifier = GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(CardColor)
            .cornerRadius(24.dp)
            .padding(PAD)
            .semantics { contentDescription = description }
            .clickable(actionStartActivity(WidgetLaunch.intent(LocalContext.current, WidgetAction.WEEK_ANALYSIS)))
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth().height(chartHeight)) {
            days.forEachIndexed { i, day ->
                Bar(
                    fill = if (day.isFuture) 0f else bars[i],
                    chartHeight = chartHeight,
                    over = day.kcal > goal,
                    modifier = GlanceModifier.defaultWeight()
                )
            }
        }
        Spacer(GlanceModifier.height(LABEL_GAP))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            days.forEach { day ->
                Text(
                    text = day.letter,
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight().height(LABEL_HEIGHT),
                    style = TextStyle(
                        color = if (day.isToday) NumberColor else LabelColor,
                        fontSize = 12.sp,
                        fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                )
            }
        }
    }
}

/** One day: a faint full-height track with the eaten share filled from the bottom. */
@Composable
private fun Bar(fill: Float, chartHeight: Dp, over: Boolean, modifier: GlanceModifier) {
    Box(
        modifier = modifier.fillMaxHeight().padding(horizontal = BAR_GAP),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = GlanceModifier.fillMaxSize().background(TonalColor).cornerRadius(10.dp)) {}
        if (fill > 0f) {
            Box(
                modifier = GlanceModifier.fillMaxWidth()
                    // At least a sliver, so a logged day never looks empty.
                    .height((chartHeight * fill).coerceAtLeast(12.dp))
                    .background(if (over) OverColor else NumberColor)
                    .cornerRadius(10.dp)
            ) {}
        }
    }
}
