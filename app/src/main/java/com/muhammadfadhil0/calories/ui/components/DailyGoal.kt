package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tubuh.CalorieBreakdown
import com.muhammadfadhil0.calories.data.tubuh.calorieBreakdown
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import java.util.Locale

/**
 * The daily calorie goal row. In auto mode it shows the computed goal with an info button that opens
 * the working ([CalorieFormulaSheet]); [breakdown] comes from the page's current state, so both the
 * row and the dialog follow every edit. In manual mode it offers a way back to auto.
 */
@Composable
fun DailyGoalRows(
    auto: Boolean,
    manualValue: String,
    breakdown: CalorieBreakdown?,
    onEdit: () -> Unit,
    onUseAuto: () -> Unit,
    /** Body weight for the protein step of the dialog; null leaves protein out. */
    proteinWeightKg: Double? = null
) {
    var showInfo by rememberSaveable { mutableStateOf(false) }
    if (showInfo) CalorieFormulaSheet(breakdown, proteinWeightKg, onDismiss = { showInfo = false })

    val value = when {
        auto && breakdown != null -> stringResource(R.string.daily_goal_auto, kcal(breakdown.goal))
        auto -> stringResource(R.string.daily_goal_auto, manualValue)
        else -> "$manualValue kcal"
    }
    InfoRow(stringResource(R.string.body_daily_goal), onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (auto) InfoButton { showInfo = true }
            EditableValue(value)
        }
    }
    if (auto) {
        // Only shown while the goal can't be calculated yet; the working itself lives behind the info button.
        if (breakdown == null) Text(
            text = stringResource(R.string.daily_goal_fill_in),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // Hands the goal back to the formula; it then follows body data and pace again.
        InfoRow(stringResource(R.string.daily_goal_use_auto), onClick = onUseAuto) {}
    }
}

/** Small "i" button that opens the auto formula. */
@Composable
fun InfoButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painter = painterResource(R.drawable.ic_info),
            contentDescription = stringResource(R.string.daily_goal_how),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun kcal(value: Int) = String.format(Locale.US, "%,d", value)


@Preview(showBackground = true)
@Composable
private fun DailyGoalRowsPreview() {
    CaloriesTheme(dynamicColor = false) {
        Column {
            DailyGoalRows(
                auto = true,
                manualValue = "2000",
                breakdown = calorieBreakdown("Male", 25, 170.0, 68.0, 63.0, "Moderate", 0.5),
                onEdit = {},
                onUseAuto = {}
            )
        }
    }
}
