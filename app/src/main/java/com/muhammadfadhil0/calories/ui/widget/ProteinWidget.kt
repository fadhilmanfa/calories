package com.muhammadfadhil0.calories.ui.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.muhammadfadhil0.calories.MainActivity
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.addDays
import com.muhammadfadhil0.calories.data.startOfDay
import com.muhammadfadhil0.calories.data.tampilan.localizedContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 1x1 home-screen widget: today's protein in grams inside a flower shape. */
class ProteinWidget : GlanceAppWidget() {
    // The number is sized from the widget's real size.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext
        val grams = withContext(Dispatchers.IO) {
            val today = startOfDay(System.currentTimeMillis())
            AppDatabase.get(app).foodDao().proteinBetween(today, addDays(today, 1))
        }
        // Below Android 13 the app's language isn't applied to a background context automatically.
        val text = localizedContext(app)
        val unit = text.getString(R.string.widget_unit_gram)
        val label = text.getString(R.string.widget_protein_word)
        provideContent { ProteinFlower(grams, unit, label, "$grams $unit $label") }
    }
}

class ProteinWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ProteinWidget()
}

// Box for the number inside the petals (valleys sit at ~0.85 of the radius), as shares of the side.
private const val NUMBER_W = 0.46f
private const val NUMBER_H = 0.40f

@Composable
private fun ProteinFlower(grams: Int, unit: String, label: String, description: String) {
    val context = LocalContext.current
    val size = LocalSize.current
    val side = minOf(size.width.value, size.height.value).takeIf { it > 0f }?.dp ?: 72.dp
    val labelSize = (side.value * 0.12f).coerceIn(9f, 13f)
    // Width-bound for long numbers, height-bound for short ones: more digits come out smaller.
    val number = remember(grams, side) { renderNumber(context, grams.toString(), side * NUMBER_W, side * NUMBER_H) }

    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()),
        contentAlignment = Alignment.Center
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_flower),
            contentDescription = null,
            colorFilter = ColorFilter.tint(CardColor),
            modifier = GlanceModifier.size(side)
        )
        Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
            // Unit beside the number, sitting on its baseline (the bitmap ends at the digits' foot).
            Row(verticalAlignment = Alignment.Vertical.Bottom) {
                Image(
                    provider = ImageProvider(number),
                    contentDescription = description,
                    colorFilter = ColorFilter.tint(NumberColor)
                )
                Spacer(GlanceModifier.width(2.dp))
                Text(
                    text = unit,
                    maxLines = 1,
                    style = TextStyle(color = LabelColor, fontSize = (labelSize * 1.2f).sp, fontWeight = FontWeight.Medium)
                )
            }
            Spacer(GlanceModifier.height(3.dp))
            Text(
                text = label,
                maxLines = 1,
                style = TextStyle(color = LabelColor, fontSize = labelSize.sp, fontWeight = FontWeight.Medium)
            )
        }
    }
}
