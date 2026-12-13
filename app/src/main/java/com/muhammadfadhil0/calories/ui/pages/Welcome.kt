package com.muhammadfadhil0.calories.ui.pages

import androidx.compose.ui.res.stringResource
import com.muhammadfadhil0.calories.ui.components.sexLabel
import com.muhammadfadhil0.calories.ui.components.mealTypeLabel
import com.muhammadfadhil0.calories.ui.components.activityLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.akun.AkunRepository
import com.muhammadfadhil0.calories.data.akun.SEXES
import com.muhammadfadhil0.calories.data.tubuh.GoalDirection
import com.muhammadfadhil0.calories.data.tubuh.MealSchedule
import com.muhammadfadhil0.calories.data.tubuh.calorieBreakdown
import com.muhammadfadhil0.calories.data.tubuh.estimateGoal
import com.muhammadfadhil0.calories.data.tubuh.goalDirection
import com.muhammadfadhil0.calories.data.tubuh.paceFor
import com.muhammadfadhil0.calories.data.tubuh.MealWindow
import com.muhammadfadhil0.calories.data.tubuh.TubuhRepository
import com.muhammadfadhil0.calories.ui.components.ChoiceSheet
import com.muhammadfadhil0.calories.ui.components.DailyGoalRows
import com.muhammadfadhil0.calories.ui.components.EditableValue
import com.muhammadfadhil0.calories.ui.components.HealthyWeightWarning
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.NumberSheet
import com.muhammadfadhil0.calories.ui.components.BirthDateSheet
import com.muhammadfadhil0.calories.ui.components.DecimalSheet
import com.muhammadfadhil0.calories.ui.components.formatBirthDate
import com.muhammadfadhil0.calories.data.tubuh.ageOn
import com.muhammadfadhil0.calories.data.tubuh.logWeight
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.muhammadfadhil0.calories.data.notifikasi.WeighInReminder
import com.muhammadfadhil0.calories.ui.components.PaceSlider
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.TimeRangeSheet
import com.muhammadfadhil0.calories.ui.components.formatTimeOfDay
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/**
 * First screen of a new account. Sex, age, height, weight and target weight must be entered (the
 * stored defaults aren't the user's), so they start empty; they also drive the automatic daily
 * goal. Activity, pace and meal times keep their defaults.
 * Edits are saved as they are made; MainActivity watches the onboarded flag and swaps in the app.
 */
@Composable
fun Welcome(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = remember { TubuhRepository(context) }
    val akun = remember { AkunRepository(context) }
    // Empty until the user enters them; the defaults in prefs would only be a guess.
    var sex by rememberSaveable { mutableStateOf("") }
    var birthDate by rememberSaveable { mutableStateOf("") }
    val age = ageOn(birthDate)
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var targetWeight by rememberSaveable { mutableStateOf("") }
    var activity by rememberSaveable { mutableStateOf(repo.activity) }
    var paceKg by rememberSaveable { mutableStateOf(repo.pace) }
    var dailyGoal by rememberSaveable { mutableStateOf(repo.dailyGoal) }
    var dailyGoalAuto by rememberSaveable { mutableStateOf(repo.dailyGoalAuto) }
    var mealSchedule by remember { mutableStateOf(repo.mealSchedule) }
    // Row label or a meal name; null means no sheet is open.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val closeSheet = { editing = null }

    fun positive(value: String) = (value.toDoubleOrNull() ?: 0.0) > 0
    val ready = sex in SEXES && age != null && age > 0 && positive(height) && positive(weight) && positive(targetWeight)
    val scope = rememberCoroutineScope()
    val complete: () -> Unit = {
        // The starting weight is the first point on the weight chart.
        scope.launch {
            logWeight(context, weight.toDouble())
            repo.onboarded = true
        }
    }
    // The weekly weigh-in reminder is on by default, so ask once here; the app goes on either way.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { complete() }
    val finish: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !WeighInReminder.canPost(context)) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            complete()
        }
    }

    val heightCm = height.toDoubleOrNull()?.takeIf { it > 0 }
    val weightKg = weight.toDoubleOrNull()?.takeIf { it > 0 }
    val targetKg = targetWeight.toDoubleOrNull()?.takeIf { it > 0 }
    val direction = if (weightKg != null && targetKg != null) goalDirection(weightKg, targetKg) else null
    // Gaining allows fewer paces; the stored choice snaps to the nearest one that fits.
    val pace = paceFor(direction ?: GoalDirection.Lose, paceKg)
    val estimate = if (ready && direction != null) {
        estimateGoal(sex, age!!, heightCm!!, weightKg!!, targetKg!!, activity, pace)
    } else null
    // Recomputed on every edit, so the goal and its info dialog always match what's on screen.
    val breakdown = if (ready) {
        calorieBreakdown(sex, age!!, heightCm!!, weightKg!!, targetKg!!, activity, pace.kgPerWeek)
    } else null
    // Keep the stored goal (and Supabase) in step with the auto value.
    LaunchedEffect(dailyGoalAuto, breakdown?.goal) {
        val goal = breakdown?.goal?.toString()
        if (dailyGoalAuto && goal != null && goal != dailyGoal) {
            dailyGoal = goal
            repo.dailyGoal = goal
        }
    }


    when (editing) {
        "Sex" -> ChoiceSheet(stringResource(R.string.body_sex), sex, SEXES, { sex = it; akun.sex = it }, closeSheet, label = { sexLabel(it) })
        "Birthday" -> BirthDateSheet(birthDate, { birthDate = it; repo.birthDate = it }, closeSheet)
        "Height" -> NumberSheet(stringResource(R.string.body_height), height, "cm", { height = it; repo.height = it }, closeSheet)
        "Weight" -> DecimalSheet(stringResource(R.string.body_weight), weight, "kg", { weight = it; repo.weight = it }, closeSheet)
        "Target weight" -> DecimalSheet(stringResource(R.string.body_target_weight), targetWeight, "kg", { targetWeight = it; repo.targetWeight = it }, closeSheet)
        "Activity" -> ChoiceSheet(stringResource(R.string.body_activity), activity, listOf("Low", "Moderate", "High"), { activity = it; repo.activity = it }, closeSheet, label = { activityLabel(it) })
        // Typing a number switches to manual; "Use automatic daily goal" switches back.
        "Daily goal" -> NumberSheet(stringResource(R.string.body_daily_goal), dailyGoal, "kcal", {
            dailyGoal = it
            repo.dailyGoal = it
            dailyGoalAuto = false
            repo.dailyGoalAuto = false
        }, closeSheet)
        in MealSchedule.MEALS -> {
            val meal = editing!!
            val window = mealSchedule.window(meal)
            TimeRangeSheet(mealTypeLabel(meal), window.start, window.end, { start, end ->
                mealSchedule = mealSchedule.with(meal, MealWindow(start, end))
                repo.mealSchedule = mealSchedule
            }, closeSheet)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.welcome_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Section(stringResource(R.string.welcome_about_you)) {
                InfoRow(stringResource(R.string.body_sex), onClick = { editing = "Sex" }, icon = R.drawable.ic_wc) { RequiredValue(if (sex.isEmpty()) "" else sexLabel(sex), "") }
            }
            Section(stringResource(R.string.body_title)) {
                InfoRow(stringResource(R.string.edit_birthday), onClick = { editing = "Birthday" }, icon = R.drawable.ic_cake) {
                    RequiredValue(if (birthDate.isEmpty()) "" else formatBirthDate(birthDate, age), "")
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow(stringResource(R.string.body_height), onClick = { editing = "Height" }, icon = R.drawable.ic_height) { RequiredValue(height, "cm") }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow(stringResource(R.string.body_weight), onClick = { editing = "Weight" }, icon = R.drawable.ic_scale) { RequiredValue(weight, "kg") }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow(stringResource(R.string.body_target_weight), onClick = { editing = "Target weight" }, icon = R.drawable.ic_flag) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HealthyWeightWarning(heightCm, targetKg)
                        RequiredValue(targetWeight, "kg")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow(stringResource(R.string.body_activity), onClick = { editing = "Activity" }, icon = R.drawable.ic_directions_run) { EditableValue(activityLabel(activity)) }
            }
            if (direction != null && direction != GoalDirection.Maintain) {
                Section(stringResource(R.string.body_your_pace)) {
                    PaceSlider(
                        direction = direction,
                        pace = pace,
                        onPaceChange = {
                            paceKg = it.kgPerWeek
                            repo.pace = it.kgPerWeek
                        },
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
                    onUseAuto = { dailyGoalAuto = true; repo.dailyGoalAuto = true }
                )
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
        // Kept outside the scroll so the way forward is always visible.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!ready) {
                Text(
                    text = stringResource(R.string.welcome_fill_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Button(onClick = finish, enabled = ready, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
                Text(stringResource(R.string.welcome_get_started))
            }
        }
    }
}

// "Required" in the error colour until a value is entered, so the missing rows stand out.
@Composable
private fun RequiredValue(value: String, unit: String) {
    if (value.isEmpty()) {
        EditableValue(stringResource(R.string.welcome_required), color = MaterialTheme.colorScheme.error)
    } else {
        EditableValue(if (unit.isEmpty()) value else "$value $unit")
    }
}

@Preview(showBackground = true)
@Composable
private fun WelcomePreview() {
    CaloriesTheme(dynamicColor = false) { Welcome() }
}
