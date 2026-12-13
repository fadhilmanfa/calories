package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/** Two side-by-side cards under the weekly chart: protein for the selected day and days within the calorie goal. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WeekStatCards(
    days: List<DayCalories>,
    goal: Int,
    protein: Int,
    proteinGoal: Int,
    streak: Int,
    modifier: Modifier = Modifier
) {
    val onTarget = days.map { it.kcal in 1..goal }

    // IntrinsicSize.Min + fillMaxHeight keeps both cards the same height.
    Row(
        modifier = modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StatCard(
            title = stringResource(R.string.macro_protein),
            value = "$protein",
            unit = "g",
            modifier = Modifier.weight(1f)
        ) {
            // Expressive wavy bar; flattens out by itself near 0% and 100% (default amplitude).
            LinearWavyProgressIndicator(
                progress = { (protein / proteinGoal.toFloat()).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                stopSize = 0.dp // no end dot, same as before
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.analysis_goal_g, proteinGoal),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        StatCard(
            title = stringResource(R.string.analysis_on_target),
            value = "${onTarget.count { it }}",
            unit = stringResource(R.string.analysis_of_days, days.size),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                onTarget.forEach { hit ->
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = if (hit) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                                shape = CircleShape
                            )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = pluralStringResource(R.plurals.week_streak, streak, streak),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WeekStatCardsPreview() {
    CaloriesTheme(dynamicColor = false) {
        WeekStatCards(
            days = listOf(
                DayCalories("2", 1850, 55), DayCalories("3", 2100, 70), DayCalories("4", 1700, 48),
                DayCalories("5", 0), DayCalories("6", 1950, 62), DayCalories("7", 1500, 40),
                DayCalories("8", 1250, 52)
            ),
            goal = 2000,
            protein = 52,
            proteinGoal = 60,
            streak = 2,
            modifier = Modifier.padding(16.dp)
        )
    }
}
