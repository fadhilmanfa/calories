package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tubuh.GoalDirection
import com.muhammadfadhil0.calories.data.tubuh.WeightEntry
import com.muhammadfadhil0.calories.data.tubuh.plainKg
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val WEEK_MS = 7 * 24 * 60 * 60 * 1000L

/**
 * Home's weight card, kept short: latest weigh-in and kg to go. When [due], it asks for this week's
 * weight. The chart and details live in Analysis (WeightProgress).
 */
@Composable
fun WeightCard(
    entries: List<WeightEntry>,
    targetKg: Double?,
    due: Boolean,
    onLog: () -> Unit,
    modifier: Modifier = Modifier,
    now: Long = System.currentTimeMillis()
) {
    val latest = entries.lastOrNull()
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.body_weight), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        // Same red dot as the Home tab, so it's clear which card it points to.
                        if (due) {
                            Spacer(Modifier.width(6.dp))
                            Badge()
                        }
                    }
                    Text(
                        text = summary(entries, targetKg),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (latest != null) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            plainKg(latest.weightKg),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "kg",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                }
            }

            if (due) {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_scale),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.weight_time_to_weigh_in),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = latest?.let { stringResource(R.string.weight_last_weigh_in, daysAgo(it.measuredAt, now)) }
                                    ?: stringResource(R.string.weight_log_to_start),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(onClick = onLog, shape = CircleShape) { Text(stringResource(R.string.weight_log)) }
                    }
                }
            } else {
                FilledTonalButton(onClick = onLog, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
                    Text(stringResource(R.string.home_log_weight))
                }
            }
        }
    }
}

/**
 * Analysis' weight section as separate cards: Start / Now / Target, then change and kg to go,
 * then the chart of every weigh-in against the target and Your plan.
 */
@Composable
fun WeightProgress(
    entries: List<WeightEntry>,
    targetKg: Double?,
    paceKgPerWeek: Double,
    modifier: Modifier = Modifier,
    now: Long = System.currentTimeMillis()
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val first = entries.firstOrNull()
        val latest = entries.lastOrNull()
        if (first == null || latest == null) {
            WeightTile(Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.weight_none_log_from_home),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }
        // IntrinsicSize.Min + fillMaxHeight keeps each row's cards the same height.
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WeightStatCard(stringResource(R.string.weight_start), plainKg(first.weightKg), Modifier.weight(1f))
            WeightStatCard(stringResource(R.string.weight_now), plainKg(latest.weightKg), Modifier.weight(1f))
            WeightStatCard(stringResource(R.string.weight_target), targetKg?.let(::plainKg) ?: "–", Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val change = ((latest.weightKg - first.weightKg) * 10).roundToInt() / 10.0
            val sign = if (change > 0) "+" else if (change < 0) "−" else "±"
            val since = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(first.measuredAt))
            WeightStatCard(stringResource(R.string.weight_since, since), "$sign${plainKg(abs(change))}", Modifier.weight(1f))
            val left = targetKg?.let { (abs(it - latest.weightKg) * 10).roundToInt() / 10.0 }
            when {
                left == null -> WeightStatCard(stringResource(R.string.weight_to_go), "–", Modifier.weight(1f))
                left < 0.5 -> WeightStatCard(stringResource(R.string.weight_target_reached), "0", Modifier.weight(1f))
                else -> WeightStatCard(stringResource(R.string.weight_to_go), plainKg(left), Modifier.weight(1f))
            }
        }
        WeightTile(Modifier.fillMaxWidth()) {
            if (entries.size >= 2) {
                WeightChart(entries, targetKg, paceKgPerWeek, now)
                ChartLegend(showTarget = targetKg != null, showPlan = paceKgPerWeek > 0 && targetKg != null)
            } else {
                Text(
                    stringResource(R.string.weight_chart_after_second),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WeightTile(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun WeightStatCard(label: String, kg: String, modifier: Modifier) {
    WeightTile(modifier.fillMaxHeight()) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(kg, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(2.dp))
                Text("kg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
            }
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Every weigh-in as a line, the target as a dashed line, and the planned path from the first weigh-in. */
@Composable
private fun WeightChart(entries: List<WeightEntry>, targetKg: Double?, paceKgPerWeek: Double, now: Long) {
    val line = MaterialTheme.colorScheme.primary
    val target = MaterialTheme.colorScheme.tertiary
    // onSurfaceVariant, not outline: outline is too faint on surfaceContainer.
    val plan = MaterialTheme.colorScheme.onSurfaceVariant
    val first = entries.first()
    val start = first.measuredAt
    // Ends at today, or a little past the last point, so the newest dot isn't on the edge.
    val end = max(now, entries.last().measuredAt) + WEEK_MS / 7
    val direction = when {
        targetKg == null -> GoalDirection.Maintain
        targetKg < first.weightKg -> GoalDirection.Lose
        targetKg > first.weightKg -> GoalDirection.Gain
        else -> GoalDirection.Maintain
    }
    // Planned weight at a time: the first weigh-in moved by the pace, stopping at the target.
    fun planned(at: Long): Double? {
        if (targetKg == null || paceKgPerWeek <= 0 || direction == GoalDirection.Maintain) return null
        val change = paceKgPerWeek * (at - start) / WEEK_MS
        return if (direction == GoalDirection.Lose) max(targetKg, first.weightKg - change) else min(targetKg, first.weightKg + change)
    }
    val values = entries.map { it.weightKg } + listOfNotNull(targetKg, planned(end))
    val pad = max(0.5, (values.max() - values.min()) * 0.1)
    val low = values.min() - pad
    val high = values.max() + pad
    val description = stringResource(R.string.weight_chart_description, plainKg(first.weightKg), plainKg(entries.last().weightKg)) +
        (targetKg?.let { stringResource(R.string.weight_chart_description_target, plainKg(it)) } ?: "")

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .semantics { contentDescription = description }
    ) {
        fun x(at: Long) = ((at - start).toFloat() / (end - start)) * size.width
        fun y(kg: Double) = ((high - kg) / (high - low)).toFloat() * size.height
        val dash = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))
        // Near-zero dashes with round caps draw as dots, so the plan never looks like the target.
        val dots = PathEffect.dashPathEffect(floatArrayOf(0.1f, 6.dp.toPx()))

        targetKg?.let {
            drawLine(target, Offset(0f, y(it)), Offset(size.width, y(it)), strokeWidth = 2.dp.toPx(), pathEffect = dash)
        }
        if (planned(start) != null) {
            // Straight until the target is reached, then flat; three points cover both.
            val reachAt = start + ((abs(first.weightKg - targetKg!!) / paceKgPerWeek) * WEEK_MS).toLong()
            val path = Path().apply {
                moveTo(x(start), y(first.weightKg))
                val bend = min(reachAt, end)
                lineTo(x(bend), y(planned(bend)!!))
                if (bend < end) lineTo(x(end), y(planned(end)!!))
            }
            drawPath(path, plan, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, pathEffect = dots))
        }
        val path = Path()
        entries.forEachIndexed { i, e ->
            if (i == 0) path.moveTo(x(e.measuredAt), y(e.weightKg)) else path.lineTo(x(e.measuredAt), y(e.weightKg))
        }
        drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        entries.forEach { drawCircle(line, radius = 4.dp.toPx(), center = Offset(x(it.measuredAt), y(it.weightKg))) }
    }
}

@Composable
private fun ChartLegend(showTarget: Boolean, showPlan: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LegendItem(stringResource(R.string.weight_your_weight), MaterialTheme.colorScheme.primary, LineStyle.Solid)
        if (showTarget) LegendItem(stringResource(R.string.weight_target), MaterialTheme.colorScheme.tertiary, LineStyle.Dashed)
        if (showPlan) LegendItem(stringResource(R.string.weight_your_plan), MaterialTheme.colorScheme.onSurfaceVariant, LineStyle.Dotted)
    }
}

private enum class LineStyle { Solid, Dashed, Dotted }

@Composable
private fun LegendItem(label: String, color: androidx.compose.ui.graphics.Color, style: LineStyle) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 18.dp, height = 8.dp)) {
            val y = size.height / 2
            when (style) {
                LineStyle.Solid -> drawLine(color, Offset(0f, y), Offset(size.width, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                LineStyle.Dashed -> drawLine(
                    color, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 3.dp.toPx()))
                )
                LineStyle.Dotted -> drawLine(
                    color, Offset(1.5.dp.toPx(), y), Offset(size.width, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 5.dp.toPx()))
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Kg left to the target; the change since the first weigh-in is already visible in the chart. */
@Composable
private fun summary(entries: List<WeightEntry>, targetKg: Double?): String {
    val latest = entries.lastOrNull() ?: return stringResource(R.string.weight_none)
    if (targetKg == null) return stringResource(R.string.weight_set_target)
    val left = (abs(targetKg - latest.weightKg) * 10).roundToInt() / 10.0
    return if (left < 0.5) stringResource(R.string.weight_target_reached) else stringResource(R.string.weight_kg_to_go, plainKg(left))
}

@Composable
private fun daysAgo(at: Long, now: Long): String {
    val days = TimeUnit.MILLISECONDS.toDays(now - at)
    return when (days) {
        0L -> stringResource(R.string.weight_today)
        1L -> stringResource(R.string.weight_yesterday)
        else -> pluralStringResource(R.plurals.weight_days_ago, days.toInt(), days.toInt())
    }
}

@Preview(showBackground = true)
@Composable
private fun WeightCardPreview() {
    val now = 1_800_000_000_000L
    val entries = listOf(72.0, 71.4, 71.1, 70.2, 69.8).mapIndexed { i, kg ->
        WeightEntry(measuredAt = now - (4 - i) * WEEK_MS - 8 * WEEK_MS / 7, weightKg = kg)
    }
    CaloriesTheme(dynamicColor = false) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            WeightCard(entries, targetKg = 65.0, due = true, onLog = {}, now = now)
            WeightCard(entries, targetKg = 65.0, due = false, onLog = {}, now = now)
            WeightProgress(entries, targetKg = 65.0, paceKgPerWeek = 0.5, now = now)
        }
    }
}
