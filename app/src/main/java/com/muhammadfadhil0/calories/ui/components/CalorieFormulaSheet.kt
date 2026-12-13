package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.data.tubuh.CalorieBreakdown
import com.muhammadfadhil0.calories.data.tubuh.GoalDirection
import com.muhammadfadhil0.calories.data.tubuh.PACES
import com.muhammadfadhil0.calories.data.tubuh.autoProteinGoal
import com.muhammadfadhil0.calories.data.tubuh.calorieBreakdown
import com.muhammadfadhil0.calories.data.tubuh.proteinPerKg
import com.muhammadfadhil0.calories.data.tubuh.sexConstant
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full-height, scrollable explanation of the automatic goals: where each formula comes from, what
 * every number means, and the working with the user's own data. Built from [breakdown], which the
 * page recomputes on every edit, so it always matches the rows behind it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalorieFormulaSheet(breakdown: CalorieBreakdown?, proteinWeightKg: Double?, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.formula_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            if (breakdown == null) {
                StepCard(number = null, title = stringResource(R.string.formula_missing_title)) {
                    Paragraph(stringResource(R.string.formula_missing_body))
                }
            } else {
                ResultCard(breakdown)
                BmrStep(breakdown)
                ActivityStep(breakdown)
                GoalStep(breakdown)
            }
            if (proteinWeightKg != null && proteinWeightKg > 0) {
                ProteinStep(proteinWeightKg, breakdown?.activity ?: "Moderate")
            }
            StepCard(number = null, title = stringResource(R.string.formula_good_to_know)) {
                Bullet(stringResource(R.string.formula_note_estimates))
                Bullet(stringResource(R.string.formula_note_adjust))
                Bullet(stringResource(R.string.formula_note_medical))
            }
            Button(onClick = close, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(stringResource(R.string.common_got_it)) }
        }
    }
}

@Composable
private fun ResultCard(b: CalorieBreakdown) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(24.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(stringResource(R.string.formula_your_goal), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(
            "${kcal(b.goal)} kcal",
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun BmrStep(b: CalorieBreakdown) {
    StepCard(number = 1, title = stringResource(R.string.formula_bmr_title)) {
        Paragraph(stringResource(R.string.formula_bmr_body))
        CalcTable {
            CalcHeader("", stringResource(R.string.formula_your_data), stringResource(R.string.formula_per_unit), "kcal")
            CalcRow(stringResource(R.string.body_weight), "${num(b.weightKg)} kg", "× 10", dec(10 * b.weightKg))
            CalcRow(stringResource(R.string.body_height), "${num(b.heightCm)} cm", "× 6.25", dec(6.25 * b.heightCm))
            CalcRow(stringResource(R.string.formula_age), stringResource(R.string.formula_age_years, b.age), "× −5", dec(-5.0 * b.age))
            CalcRow(stringResource(R.string.body_sex), sexLabel(b.sex), "", signed(sexConstant(b.sex)))
            CalcTotal("BMR", "${kcal(b.bmr.roundToInt())} kcal")
        }
        Subtitle(stringResource(R.string.formula_numbers_mean))
        Bullet(stringResource(R.string.formula_bullet_weight))
        Bullet(stringResource(R.string.formula_bullet_height))
        Bullet(stringResource(R.string.formula_bullet_age))
        Bullet(stringResource(R.string.formula_bullet_sex))
    }
}

@Composable
private fun ActivityStep(b: CalorieBreakdown) {
    StepCard(number = 2, title = stringResource(R.string.formula_maintenance_title)) {
        Paragraph(stringResource(R.string.formula_maintenance_body))
        CalcTable {
            CalcHeader(stringResource(R.string.body_activity), stringResource(R.string.formula_exercise), "", stringResource(R.string.formula_factor))
            ACTIVITY_LEVELS.forEach { (name, description, factor) ->
                CalcRow(activityLabel(name), stringResource(description), "", "× $factor", selected = name == b.activity)
            }
        }
        Equation("${kcal(b.bmr.roundToInt())} × ${b.factor}", "${kcal(b.maintenance)} kcal")
    }
}

@Composable
private fun GoalStep(b: CalorieBreakdown) {
    StepCard(number = 3, title = stringResource(R.string.formula_goal_title)) {
        when (b.direction) {
            GoalDirection.Maintain -> {
                Paragraph(stringResource(R.string.formula_goal_maintain))
                Equation(stringResource(R.string.formula_maintenance), "${kcal(b.maintenance)} kcal")
            }
            GoalDirection.Lose, GoalDirection.Gain -> {
                val losing = b.direction == GoalDirection.Lose
                Paragraph(stringResource(if (losing) R.string.formula_goal_lose else R.string.formula_goal_gain))
                val paces = if (losing) PACES else PACES.filter { it.kgPerWeek <= 0.5 }
                CalcTable {
                    CalcHeader(stringResource(R.string.formula_pace), stringResource(R.string.formula_per_week), "", stringResource(R.string.formula_per_day))
                    paces.forEach {
                        CalcRow(
                            paceLabel(it), "${num(it.kgPerWeek)} kg", "",
                            (if (losing) "−" else "+") + kcal(it.kcalPerDay),
                            selected = it == b.pace
                        )
                    }
                }
                val operator = if (losing) "−" else "+"
                Equation("${kcal(b.maintenance)} $operator ${kcal(abs(b.adjustment))}", "${kcal(b.beforeMinimum)} kcal")
                if (b.cappedByMinimum) {
                    Paragraph(
                        stringResource(
                            if (b.sex == "Female") R.string.formula_min_female else R.string.formula_min_male,
                            kcal(b.minimum)
                        ),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        Equation(stringResource(R.string.formula_goal_rounded), "${kcal(b.goal)} kcal", emphasized = true)
    }
}

@Composable
private fun ProteinStep(weightKg: Double, activity: String) {
    StepCard(number = null, title = stringResource(R.string.body_protein_goal)) {
        Paragraph(stringResource(R.string.formula_protein_body))
        CalcTable {
            CalcHeader(stringResource(R.string.body_activity), "", "", stringResource(R.string.formula_g_per_kg))
            ACTIVITY_LEVELS.forEach { (name, _, _) ->
                CalcRow(activityLabel(name), "", "", "${proteinPerKg(name)} g", selected = name == activity)
            }
        }
        Equation("${num(weightKg)} kg × ${proteinPerKg(activity)} g", "${autoProteinGoal(weightKg, activity)} g", emphasized = true)
    }
}

// --- layout pieces ---

@Composable
private fun StepCard(number: Int?, title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(24.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (number != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("$number", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        content()
    }
}

@Composable
private fun Paragraph(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
}

@Composable
private fun Subtitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Bullet(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A rounded table on the page background, so the numbers stand apart from the explanation. */
@Composable
private fun CalcTable(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        content = content
    )
}

// Fixed column weights keep every row of a table aligned.
private val COLUMNS = floatArrayOf(1.1f, 1.3f, 1f, 1.1f)

@Composable
private fun CalcHeader(c1: String, c2: String, c3: String, c4: String) {
    TableLine(c1, c2, c3, c4, MaterialTheme.colorScheme.onSurfaceVariant)
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun CalcRow(label: String, input: String, factor: String, value: String, selected: Boolean = false) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (selected) Modifier.background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(8.dp))
                else Modifier
            )
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(COLUMNS[0]), style = MaterialTheme.typography.bodyMedium, color = color,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        Text(input, Modifier.weight(COLUMNS[1]), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(factor, Modifier.weight(COLUMNS[2]), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(COLUMNS[3]), style = MaterialTheme.typography.bodyMedium, color = color, textAlign = TextAlign.End,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun TableLine(c1: String, c2: String, c3: String, c4: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp)) {
        Text(c1, Modifier.weight(COLUMNS[0]), style = MaterialTheme.typography.labelSmall, color = color)
        Text(c2, Modifier.weight(COLUMNS[1]), style = MaterialTheme.typography.labelSmall, color = color)
        Text(c3, Modifier.weight(COLUMNS[2]), style = MaterialTheme.typography.labelSmall, color = color)
        Text(c4, Modifier.weight(COLUMNS[3]), style = MaterialTheme.typography.labelSmall, color = color, textAlign = TextAlign.End)
    }
}

@Composable
private fun CalcTotal(label: String, value: String) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
}

/** One line of working, e.g. "2,515 − 500 = 2,015 kcal". */
@Composable
private fun Equation(left: String, result: String, emphasized: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (emphasized) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            left,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        )
        Text(
            "= $result",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (emphasized) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary
        )
    }
}

// Name, typical exercise, factor; the factors are the standard ones used with BMR formulas.
private val ACTIVITY_LEVELS = listOf(
    Triple("Low", R.string.formula_days_low, 1.375),
    Triple("Moderate", R.string.formula_days_moderate, 1.55),
    Triple("High", R.string.formula_days_high, 1.725)
)

private fun kcal(value: Int) = String.format(Locale.US, "%,d", value)

// 1062.5 -> "1,062.5", 680.0 -> "680", -125.0 -> "−125"
private fun dec(value: Double): String {
    val text = if (value % 1.0 == 0.0) String.format(Locale.US, "%,d", abs(value).toLong())
    else String.format(Locale.US, "%,.1f", abs(value))
    return if (value < 0) "−$text" else text
}

private fun signed(value: Int) = if (value < 0) "−${abs(value)}" else "+$value"

// 68.0 -> "68", 68.5 -> "68.5"
private fun num(value: Double) = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

@Preview(showBackground = true, heightDp = 1600)
@Composable
private fun CalorieFormulaContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        val b = calorieBreakdown("Female", 30, 160.0, 60.0, 55.0, "Low", 1.0)
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ResultCard(b)
            BmrStep(b)
            ActivityStep(b)
            GoalStep(b)
            ProteinStep(60.0, "Low")
        }
    }
}
