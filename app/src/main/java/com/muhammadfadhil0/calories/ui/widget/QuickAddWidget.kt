package com.muhammadfadhil0.calories.ui.widget

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tampilan.localizedContext

/** Home-screen shortcut to scan a meal or enter one by hand. */
class QuickAddWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Below Android 13 the app's language isn't applied to a background context automatically.
        val text = localizedContext(context.applicationContext)
        val scan = text.getString(R.string.widget_quick_scan)
        val manual = text.getString(R.string.widget_quick_manual)
        provideContent { QuickAddCard(scan, manual) }
    }

    // Widget picker preview (Android 15+): the same two buttons.
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val text = localizedContext(context.applicationContext)
        val scan = text.getString(R.string.widget_quick_scan)
        val manual = text.getString(R.string.widget_quick_manual)
        provideContent { QuickAddCard(scan, manual) }
    }
}

class QuickAddWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickAddWidget()
}

@Composable
private fun QuickAddCard(scan: String, manual: String) {
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier.fillMaxSize()
            .appWidgetBackground()
            .background(CardColor)
            .cornerRadius(24.dp)
            .padding(6.dp)
    ) {
        QuickButton(
            label = scan,
            icon = R.drawable.ic_photo_camera,
            background = FilledColor,
            content = OnFilledColor,
            intent = WidgetLaunch.intent(context, WidgetAction.SCAN),
            modifier = GlanceModifier.defaultWeight()
        )
        Spacer(GlanceModifier.width(6.dp))
        QuickButton(
            label = manual,
            icon = R.drawable.ic_add,
            background = TonalColor,
            content = NumberColor,
            intent = WidgetLaunch.intent(context, WidgetAction.MANUAL),
            modifier = GlanceModifier.defaultWeight()
        )
    }
}

@Composable
private fun QuickButton(
    label: String,
    @DrawableRes icon: Int,
    background: ColorProvider,
    content: ColorProvider,
    intent: Intent,
    modifier: GlanceModifier
) {
    Column(
        modifier = modifier.fillMaxHeight()
            .background(background)
            .cornerRadius(16.dp)
            .clickable(actionStartActivity(intent))
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(content),
            modifier = GlanceModifier.size(24.dp)
        )
        Spacer(GlanceModifier.defaultWeight())
        Text(
            text = label,
            maxLines = 1,
            style = TextStyle(color = content, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        )
    }
}
