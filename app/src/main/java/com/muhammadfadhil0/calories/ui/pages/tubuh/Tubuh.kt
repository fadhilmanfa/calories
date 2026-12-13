package com.muhammadfadhil0.calories.ui.pages.tubuh

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.muhammadfadhil0.calories.ui.components.mealTypeLabel
import com.muhammadfadhil0.calories.ui.components.activityLabel
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.akun.AkunRepository
import com.muhammadfadhil0.calories.data.akun.SEXES
import com.muhammadfadhil0.calories.data.tubuh.GoalDirection
import com.muhammadfadhil0.calories.data.tubuh.MealSchedule
import com.muhammadfadhil0.calories.data.tubuh.MealWindow
import com.muhammadfadhil0.calories.data.tubuh.calorieBreakdown
import com.muhammadfadhil0.calories.data.tubuh.estimateGoal
import com.muhammadfadhil0.calories.data.tubuh.goalDirection
import com.muhammadfadhil0.calories.data.tubuh.paceFor
import com.muhammadfadhil0.calories.data.tubuh.TubuhRepository
import com.muhammadfadhil0.calories.data.tubuh.autoProteinGoal
import com.muhammadfadhil0.calories.ui.components.CalorieFormulaSheet
import com.muhammadfadhil0.calories.ui.components.ChoiceSheet
import com.muhammadfadhil0.calories.ui.components.DailyGoalRows
import com.muhammadfadhil0.calories.ui.components.InfoButton
import com.muhammadfadhil0.calories.ui.components.EditableValue
import com.muhammadfadhil0.calories.ui.components.HealthyWeightWarning
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.NumberSheet
import com.muhammadfadhil0.calories.ui.components.PaceSlider
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.BirthDateSheet
import com.muhammadfadhil0.calories.ui.components.DecimalSheet
import com.muhammadfadhil0.calories.ui.components.formatBirthDate
import com.muhammadfadhil0.calories.data.tubuh.ageOn
import com.muhammadfadhil0.calories.data.tubuh.logWeight
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.muhammadfadhil0.calories.ui.components.TimeRangeSheet
import com.muhammadfadhil0.calories.ui.components.formatTimeOfDay
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

@Composable
fun Tubuh(onBack: () -> Unit, modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val repo = TubuhRepository(context)
    val scope = rememberCoroutineScope()
    var birthDate by remember { mutableStateOf(repo.birthDate) }
    // Older accounts may only have a typed age; it stays in use until a birthday is set.
    val ageYears = ageOn(birthDate) ?: repo.age.toIntOrNull()?.takeIf { it > 0 }
    var height by remember { mutableStateOf(repo.height) }
    var weight by remember { mutableStateOf(repo.weight) }
    var targetWeight by remember { mutableStateOf(repo.targetWeight) }
    var dailyGoal by remember { mutableStateOf(repo.dailyGoal) }
    var dailyGoalAuto by remember { mutableStateOf(repo.dailyGoalAuto) }
    var activity by remember { mutableStateOf(repo.activity) }
    var paceKg by remember { mutableStateOf(repo.pace) }
    val sex = remember { AkunRepository(context).sex }
    var proteinGoal by remember { mutableStateOf(repo.proteinGoal) }
    var mealSchedule by remember { mutableStateOf(repo.mealSchedule) }
    // Same rule as repo.proteinGoalGrams, but from local state so the row updates as weight/activity change.
    val proteinIsAuto = (proteinGoal.toIntOrNull() ?: 0) <= 0
    val proteinGrams = if (proteinIsAuto) autoProteinGoal(weight.toDoubleOrNull() ?: 0.0, activity) else proteinGoal.toInt()
    // Same pace logic as Welcome, so both pages show the same slider and estimate.
    val heightCm = height.toDoubleOrNull()?.takeIf { it > 0 }
    val weightKg = weight.toDoubleOrNull()?.takeIf { it > 0 }
    val targetKg = targetWeight.toDoubleOrNull()?.takeIf { it > 0 }
    val direction = if (weightKg != null && targetKg != null) goalDirection(weightKg, targetKg) else null
    val pace = paceFor(direction ?: GoalDirection.Lose, paceKg)
    // The estimate needs sex and age too; without them the slider still shows the monthly change.
    val estimate = if (direction != null && heightCm != null && ageYears != null && sex in SEXES) {
        estimateGoal(sex, ageYears, heightCm, weightKg!!, targetKg!!, activity, pace)
    } else null
    // Recomputed on every edit, so the goal and its info dialog follow the rows above.
    val breakdown = if (heightCm != null && weightKg != null && targetKg != null && ageYears != null && sex in SEXES) {
        calorieBreakdown(sex, ageYears, heightCm, weightKg, targetKg, activity, pace.kgPerWeek)
    } else null
    // Keep the stored goal (and Supabase) in step with the auto value.
    LaunchedEffect(dailyGoalAuto, breakdown?.goal) {
        val goal = breakdown?.goal?.toString()
        if (dailyGoalAuto && goal != null && goal != dailyGoal) {
            dailyGoal = goal
            repo.dailyGoal = goal
        }
    }
    var showProteinInfo by remember { mutableStateOf(false) }
    if (showProteinInfo) {
        CalorieFormulaSheet(breakdown, weightKg, onDismiss = { showProteinInfo = false })
    }
    // Label of the row being edited; null means no sheet is open.
    var editing by remember { mutableStateOf<String?>(null) }
    val closeSheet = { editing = null }

    when (editing) {
        "Birthday" -> BirthDateSheet(birthDate, { birthDate = it; repo.birthDate = it }, closeSheet)
        "Height" -> NumberSheet(stringResource(R.string.body_height), height, "cm", { height = it; repo.height = it }, closeSheet)
        // Logged as a weigh-in too, so the chart and the profile weight never disagree.
        "Weight" -> DecimalSheet(stringResource(R.string.body_weight), weight, "kg", { weight = it; scope.launch { logWeight(context, it.toDouble()) } }, closeSheet)
        "Target weight" -> DecimalSheet(stringResource(R.string.body_target_weight), targetWeight, "kg", { targetWeight = it; repo.targetWeight = it }, closeSheet)
        // Typing a number switches to manual; "Use automatic daily goal" switches back.
        "Daily goal" -> NumberSheet(stringResource(R.string.body_daily_goal), dailyGoal, "kcal", {
            dailyGoal = it
            repo.dailyGoal = it
            dailyGoalAuto = false
            repo.dailyGoalAuto = false
        }, closeSheet)
        "Protein goal" -> NumberSheet(stringResource(R.string.body_protein_goal), "$proteinGrams", "g", { proteinGoal = it; repo.proteinGoal = it }, closeSheet)
        "Activity" -> ChoiceSheet(stringResource(R.string.body_activity), activity, listOf("Low", "Moderate", "High"), { activity = it; repo.activity = it }, closeSheet, label = { activityLabel(it) })
        in MealSchedule.MEALS -> {
            val meal = editing!!
            val window = mealSchedule.window(meal)
            TimeRangeSheet(mealTypeLabel(meal), window.start, window.end, { start, end ->
                mealSchedule = mealSchedule.with(meal, MealWindow(start, end))
                repo.mealSchedule = mealSchedule
            }, closeSheet)
        }
    }

    SettingsSubPage(stringResource(R.string.body_title), onBack, modifier, topPadding, bottomPadding) {
        Section(stringResource(R.string.body_title)) {
            InfoRow(stringResource(R.string.edit_birthday), onClick = { editing = "Birthday" }, icon = R.drawable.ic_cake) {
                EditableValue(
                    if (birthDate.isEmpty() && ageYears != null) pluralStringResource(R.plurals.age_years, ageYears, ageYears) else formatBirthDate(birthDate, ageYears)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.body_height), onClick = { editing = "Height" }, icon = R.drawable.ic_height) { EditableValue("$height cm") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.body_weight), onClick = { editing = "Weight" }, icon = R.drawable.ic_scale) { EditableValue("$weight kg") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.body_target_weight), onClick = { editing = "Target weight" }, icon = R.drawable.ic_flag) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HealthyWeightWarning(heightCm, targetKg)
                    EditableValue("$targetWeight kg")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.body_activity), onClick = { editing = "Activity" }, icon = R.drawable.ic_directions_run) {
                EditableValue(activityLabel(activity))
            }
        }
        if (direction != null && direction != GoalDirection.Maintain) {
            Section(stringResource(R.string.body_your_pace)) {
                PaceSlider(
                    direction = direction,
                    pace = pace,
                    onPaceChange = { paceKg = it.kgPerWeek; repo.pace = it.kgPerWeek },
                    estimate = estimate,
                    targetText = targetWeight
                )
            }
        }
        Section(stringResource(R.string.body_daily_calories)) {
            DailyGoalRows(
                auto = dailyGoalAuto,
                manualValue = dailyGoal,
                breakdown = breakdown,
                onEdit = { editing = "Daily goal" },
                onUseAuto = { dailyGoalAuto = true; repo.dailyGoalAuto = true },
                proteinWeightKg = if (proteinIsAuto) weightKg else null
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.body_protein_goal), onClick = { editing = "Protein goal" }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (proteinIsAuto) InfoButton { showProteinInfo = true }
                    EditableValue(if (proteinIsAuto) stringResource(R.string.body_protein_auto, proteinGrams) else "$proteinGrams g")
                }
            }
            if (!proteinIsAuto) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Clearing the saved number hands the goal back to weight × activity.
                InfoRow(stringResource(R.string.body_use_auto_protein), onClick = { proteinGoal = ""; repo.proteinGoal = "" }) {}
            }
        }
        Section(stringResource(R.string.body_meal_times)) {
            MealSchedule.MEALS.forEachIndexed { index, meal ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val window = mealSchedule.window(meal)
                InfoRow(mealTypeLabel(meal), onClick = { editing = meal }) {
                    EditableValue("${formatTimeOfDay(context, window.start)} – ${formatTimeOfDay(context, window.end)}")
                }
            }
            Text(
                text = stringResource(R.string.body_meal_times_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TubuhPreview() {
    CaloriesTheme(dynamicColor = false) { Tubuh(onBack = {}) }
}
