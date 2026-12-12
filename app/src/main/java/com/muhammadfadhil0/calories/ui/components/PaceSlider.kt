package com.muhammadfadhil0.calories.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tubuh.GoalDirection
import com.muhammadfadhil0.calories.data.tubuh.GoalEstimate
import com.muhammadfadhil0.calories.data.tubuh.PACES
import com.muhammadfadhil0.calories.data.tubuh.Pace
import com.muhammadfadhil0.calories.data.tubuh.pacesFor
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

/**
 * Stepped slider for how fast to reach the target weight. Top to bottom: the chosen level, the
 * slider with its stops, the monthly change / duration / goal date, then any warning. The date is
 * only shown, never entered: a pace can't be "missed" the way a deadline can.
 */
@Composable
fun PaceSlider(
    direction: GoalDirection,
    pace: Pace,
    onPaceChange: (Pace) -> Unit,
    estimate: GoalEstimate?,
    targetText: String,
    modifier: Modifier = Modifier
) {
    val options = pacesFor(direction)
    val index = options.indexOf(pace).coerceAtLeast(0)
    val extreme = pace.kgPerWeek >= PACES.last().kgPerWeek
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = pace.label,
                style = MaterialTheme.typography.titleMedium,
                color = if (extreme) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            if (extreme) WarningIcon(MaterialTheme.colorScheme.error, 20)
        }
        Slider(
            value = index.toFloat(),
            onValueChange = { onPaceChange(options[it.roundToInt().coerceIn(options.indices)]) },
            valueRange = 0f..(options.size - 1).toFloat(),
            // steps counts the stops between the two ends.
            steps = (options.size - 2).coerceAtLeast(0)
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            options.forEach { option ->
                val color = if (option == pace) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Text(text = option.label, style = MaterialTheme.typography.labelSmall, color = color)
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        val verb = if (direction == GoalDirection.Gain) "Gain" else "Lose"
        // When the daily minimum slows the pace, show the real monthly change, not the chosen one.
        val perMonth = estimate?.kgPerWeek?.let { it * 4.3 } ?: pace.kgPerMonth
        DetailLine("$verb per month", "about ${formatKg(perMonth)} kg")
        if (estimate != null) {
            DetailLine("Duration", formatDuration(estimate.weeks))
            DetailLine("Goal", "$targetText kg by ${estimate.date.format(DATE_FORMAT)}")
        }
        val warning = when {
            estimate?.cappedByMinimum == true ->
                "Your daily calories can't go lower safely, so you'd lose about ${formatKg(estimate.kgPerWeek)} kg a week."
            extreme -> "Hard to keep up and may cost muscle."
            else -> null
        }
        warning?.let {
            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WarningIcon(MaterialTheme.colorScheme.error, 18)
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun WarningIcon(tint: Color, sizeDp: Int) {
    Icon(
        painter = painterResource(R.drawable.ic_warning),
        contentDescription = "Warning",
        tint = tint,
        modifier = Modifier.size(sizeDp.dp)
    )
}

private val DATE_FORMAT = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

// Under two months reads better in weeks; past that, months with the weeks in brackets.
private fun formatDuration(weeks: Int): String {
    if (weeks < 9) return if (weeks == 1) "about 1 week" else "about $weeks weeks"
    val months = (weeks / 4.3 * 2).roundToInt() / 2.0
    return "about ${formatKg(months)} months ($weeks weeks)"
}

// 2.0 -> "2", 1.5 -> "1.5"
private fun formatKg(kg: Double): String {
    val rounded = (kg * 10).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
}

@Preview(showBackground = true)
@Composable
private fun PaceSliderPreview() {
    CaloriesTheme(dynamicColor = false) {
        PaceSlider(
            direction = GoalDirection.Lose,
            pace = PACES[1],
            onPaceChange = {},
            estimate = GoalEstimate(10, LocalDate.of(2027, 2, 20), 0.5, false),
            targetText = "63"
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PaceSliderExtremePreview() {
    CaloriesTheme(dynamicColor = false) {
        PaceSlider(
            direction = GoalDirection.Lose,
            pace = PACES.last(),
            onPaceChange = {},
            estimate = GoalEstimate(18, LocalDate.of(2027, 4, 17), 0.28, true),
            targetText = "63"
        )
    }
}
