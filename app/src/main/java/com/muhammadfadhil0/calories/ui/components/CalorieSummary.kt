package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import com.muhammadfadhil0.calories.ui.theme.LeagueGothic

@Composable
fun CalorieSummary(
    consumed: Int,
    goal: Int,
    modifier: Modifier = Modifier,
    unit: String = "kcal",
    // Replaces "x remaining", e.g. for a week's daily average.
    caption: String? = null,
    // Rolls the number up from 0 once the surrounding LoadingFade has finished fading in.
    countUp: Boolean = false
) {
    val remaining = (goal - consumed).coerceAtLeast(0)

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val numberStyle = MaterialTheme.typography.displayLarge.copy(
                fontFamily = LeagueGothic,
                fontSize = 120.sp,
                lineHeight = 120.sp
            )
            if (countUp) {
                RollingNumber(
                    value = consumed,
                    start = LocalContentRevealed.current,
                    modifier = Modifier.alignByBaseline(),
                    style = numberStyle,
                    color = MaterialTheme.colorScheme.onBackground
                )
            } else {
                Text(
                    text = "$consumed",
                    modifier = Modifier.alignByBaseline(),
                    style = numberStyle,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = unit,
                modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = caption ?: stringResource(R.string.summary_remaining, remaining),
            modifier = Modifier.offset(y = (-12).dp), // narrows the gap left by the big number's line height
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CalorieSummaryPreview() {
    CaloriesTheme(dynamicColor = false) {
        CalorieSummary(consumed = 1250, goal = 2000, modifier = Modifier.padding(24.dp))
    }
}
