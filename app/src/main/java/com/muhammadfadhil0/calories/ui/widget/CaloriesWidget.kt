package com.muhammadfadhil0.calories.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import com.muhammadfadhil0.calories.MainActivity
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.startOfDay
import com.muhammadfadhil0.calories.data.tampilan.localizedContext
import com.muhammadfadhil0.calories.data.tubuh.TubuhRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Remaining calories for today: goal minus what was eaten, never negative (same as Home). */
internal fun remainingKcal(consumed: Int, goal: Int): Int = (goal - consumed).coerceAtLeast(0)

/** Home-screen widget with today's remaining calories, the number filling the card. */
class CaloriesWidget : GlanceAppWidget() {
    // The composable needs the widget's real size so the number can grow to fill it.
    override val sizeMode: SizeMode = SizeMode.Exact
    // Picker previews have no real size, so render a few and let the launcher pick the closest.
    override val previewSizeMode: PreviewSizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(180.dp, 180.dp), DpSize(250.dp, 250.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appContext = context.applicationContext
        val (consumed, goal) = withContext(Dispatchers.IO) {
            val today = startOfDay(System.currentTimeMillis())
            val eaten = AppDatabase.get(appContext).foodDao().kcalBetween(today, addDays(today, 1))
            eaten to TubuhRepository(appContext).dailyGoalKcal
        }
        // Below Android 13 the app's language isn't applied to a background context automatically.
        val content = caloriesContent(localizedContext(appContext), consumed, goal)
        provideContent { WidgetCard(content) }
    }

    // Widget picker preview (Android 15+): sample numbers, never the user's own.
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val content = caloriesContent(localizedContext(context.applicationContext), consumed = 1240, goal = 2000)
        provideContent { WidgetCard(content) }
    }
}

private data class WidgetContent(
    val remaining: Int,
    val label: String,
    val progressText: String,
    val over: Boolean,
    val description: String
)

private fun caloriesContent(text: Context, consumed: Int, goal: Int): WidgetContent {
    val remaining = remainingKcal(consumed, goal)
    val unit = text.getString(R.string.widget_unit)
    return WidgetContent(
        remaining = remaining,
        label = text.getString(R.string.widget_remaining_label),
        progressText = "$consumed / $goal $unit",
        over = consumed > goal,
        description = "$remaining $unit ${text.getString(R.string.widget_remaining)}"
    )
}

class CaloriesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CaloriesWidget()
}

/** Refreshes placed widgets after local data changes; a no-op when none are on the home screen. */
object CaloriesWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    suspend fun refresh(context: Context) {
        val app = context.applicationContext
        runCatching { CaloriesWidget().updateAll(app) }
        runCatching { WeekWidget().updateAll(app) }
        runCatching { ProteinWidget().updateAll(app) }
        // Only its labels change (language), but it is cheap to redraw with the rest.
        runCatching { QuickAddWidget().updateAll(app) }
    }

    fun request(context: Context) {
        val app = context.applicationContext
        scope.launch { refresh(app) }
    }
}

// Poster look: inverted card, labels top-left, the number bleeding off the bottom edge.
private val PAD_X = 16.dp
private val PAD_TOP = 18.dp
private val LABEL_ROW = 44.dp
private val NUMBER_GAP = 6.dp
private val NUMBER_INSET = 12.dp
// Share of the digits' height cut off by the card's bottom edge.
private const val BLEED = 0.14f

@Composable
private fun WidgetCard(content: WidgetContent) {
    val context = LocalContext.current
    val size = LocalSize.current
    val cardWidth = if (size.width.value > 0f) size.width else 180.dp
    val cardHeight = if (size.height.value > 0f) size.height else 180.dp
    val numberWidth = cardWidth - NUMBER_INSET * 2
    val numberHeight = cardHeight - PAD_TOP - LABEL_ROW - NUMBER_GAP
    val number = remember(content.remaining, numberWidth, numberHeight) {
        renderNumber(context, content.remaining.toString(), numberWidth, numberHeight, bleed = BLEED)
    }
    val labelStyle = TextStyle(color = LabelColor, fontSize = 18.sp, fontWeight = FontWeight.Medium)

    Box(
        modifier = GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(CardColor)
            .cornerRadius(24.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Column(modifier = GlanceModifier.padding(start = PAD_X, end = PAD_X, top = PAD_TOP)) {
            Text(text = content.label, maxLines = 1, style = labelStyle)
            Text(
                text = content.progressText,
                maxLines = 1,
                style = TextStyle(color = if (content.over) OverColor else LabelColor, fontSize = 14.sp)
            )
        }
        Box(
            modifier = GlanceModifier.fillMaxSize().padding(start = NUMBER_INSET),
            contentAlignment = Alignment.BottomStart
        ) {
            // Glance Text only knows system fonts, so League Gothic is drawn to a tinted bitmap.
            Image(
                provider = ImageProvider(number),
                contentDescription = content.description,
                colorFilter = ColorFilter.tint(NumberColor)
            )
        }
    }
}
