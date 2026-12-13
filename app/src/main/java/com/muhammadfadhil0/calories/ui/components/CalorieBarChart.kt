package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlin.math.max

data class DayCalories(val label: String, val kcal: Int, val proteinG: Int = 0)

private val ChartHeight = 190.dp
private val IconAreaHeight = 48.dp // icon 18 + gaps + value label

// One series, so one color and no legend. A check marks logged days within the goal, a warning marks days over it.
// Tap a bar to read its value. [compact] fits a whole month: thin bars, no icons, and only every 5th label.
@Composable
fun CalorieBarChart(
    days: List<DayCalories>,
    goal: Int,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    initialSelected: Int = days.lastIndex
) {
    // Keyed so a new period starts on its own default bar instead of the old index.
    var selected by rememberSaveable(days.size, initialSelected) { mutableIntStateOf(initialSelected) }
    val maxValue = max(goal, days.maxOfOrNull { it.kcal } ?: 0)
    val barColor = MaterialTheme.colorScheme.primary
    val barArea = ChartHeight - IconAreaHeight // the rest is reserved for the icon and value label above the tallest bar

    val nothingLogged = stringResource(R.string.chart_nothing_logged)
    val overGoalText = stringResource(R.string.chart_over_goal)
    val withinGoal = stringResource(R.string.chart_within_goal)
    Column(modifier = modifier.fillMaxWidth()) {
        if (days.all { it.kcal == 0 }) {
            Column(
                modifier = Modifier.fillMaxWidth().height(ChartHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_bar_chart),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.chart_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            return@Column
        }

        Row(modifier = Modifier.fillMaxWidth().height(ChartHeight)) {
            days.forEachIndexed { i, day ->
                val isSelected = i == selected
                val overGoal = day.kcal > goal
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            contentDescription = "${day.label}, ${day.kcal} kcal, " + when {
                                day.kcal == 0 -> nothingLogged
                                overGoal -> overGoalText
                                else -> withinGoal
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { selected = i },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    if (isSelected) {
                        Text(
                            text = "${day.kcal}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                    }
                    // The icon (not just colour) carries the state. No icon for a day with nothing logged.
                    if (day.kcal > 0 && !compact) Box(
                        modifier = Modifier
                            .size(18.dp)
                            .background(
                                color = if (overGoal) MaterialTheme.colorScheme.error else barColor,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(if (overGoal) R.drawable.ic_priority_high else R.drawable.ic_check),
                            contentDescription = null,
                            tint = if (overGoal) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(if (compact) 6.dp else 20.dp)
                            .height(barArea * (day.kcal / maxValue.toFloat()))
                            .background(
                                color = if (isSelected) barColor else barColor.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                            )
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, day ->
                // Day 1 and every 5th day; all 31 labels would overlap.
                val showLabel = !compact || i == 0 || (i + 1) % 5 == 0
                Text(
                    text = if (showLabel) day.label else "",
                    softWrap = false,
                    // Unbounded so "30" can spill over its ~10dp compact slot instead of being clipped.
                    modifier = Modifier.weight(1f).wrapContentWidth(unbounded = true),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == selected) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CalorieBarChartPreview() {
    CaloriesTheme(dynamicColor = false) {
        CalorieBarChart(
            days = listOf(
                DayCalories("2", 1850), DayCalories("3", 2100), DayCalories("4", 1700),
                DayCalories("5", 2300), DayCalories("6", 1950), DayCalories("7", 1500),
                DayCalories("8", 1250)
            ),
            goal = 2000,
            modifier = Modifier.padding(24.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CalorieBarChartCompactPreview() {
    CaloriesTheme(dynamicColor = false) {
        CalorieBarChart(
            days = (1..31).map { DayCalories("$it", if (it % 4 == 0) 0 else 1400 + (it * 137) % 900) },
            goal = 2000,
            modifier = Modifier.padding(24.dp),
            compact = true
        )
    }
}
