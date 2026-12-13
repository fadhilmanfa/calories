package com.muhammadfadhil0.calories.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.ai.AiPlan
import com.muhammadfadhil0.calories.data.tubuh.Pace
import com.muhammadfadhil0.calories.data.tampilan.AppLanguage

// Settings are stored and synced with their English values; these give the text shown for them.

@Composable
fun themeLabel(value: String): String = when (value) {
    "System" -> stringResource(R.string.theme_system)
    "Light" -> stringResource(R.string.theme_light)
    "Dark" -> stringResource(R.string.theme_dark)
    else -> value
}

@Composable
fun activityLabel(value: String): String = when (value) {
    "Low" -> stringResource(R.string.activity_low)
    "Moderate" -> stringResource(R.string.activity_moderate)
    "High" -> stringResource(R.string.activity_high)
    else -> value
}

@Composable
fun sexLabel(value: String): String = when (value) {
    "Male" -> stringResource(R.string.sex_male)
    "Female" -> stringResource(R.string.sex_female)
    else -> value
}

@Composable
fun mealTypeLabel(value: String): String = when (value) {
    "Breakfast" -> stringResource(R.string.meal_breakfast)
    "Lunch" -> stringResource(R.string.meal_lunch)
    "Dinner" -> stringResource(R.string.meal_dinner)
    "Snack" -> stringResource(R.string.meal_snack)
    else -> value
}

/** Each language is named in itself, so it can be found whatever the current language is. */
@Composable
fun languageLabel(value: String): String = when (AppLanguage.from(value)) {
    AppLanguage.System -> stringResource(R.string.language_system)
    AppLanguage.English -> "English"
    AppLanguage.Indonesian -> "Bahasa Indonesia"
}

/** The saved name, or the placeholder in the current language while none was entered. */
@Composable
fun displayName(name: String): String =
    if (name == "Your name" || name.isBlank()) stringResource(R.string.akun_your_name) else name

@Composable
fun aiPlanLabel(plan: AiPlan): String = when (plan) {
    AiPlan.PRO -> "Pro"
    AiPlan.FREE -> stringResource(R.string.ai_plan_free)
    AiPlan.BYOK -> stringResource(R.string.ai_plan_byok)
}

/** Provider names are brands; only "Custom" is a word. */
@Composable
fun providerLabel(value: String): String = if (value == "Custom") stringResource(R.string.ai_provider_custom) else value

@Composable
fun paceLabel(pace: Pace): String = when (pace.label) {
    "Light" -> stringResource(R.string.pace_light)
    "Moderate" -> stringResource(R.string.pace_moderate)
    "Fast" -> stringResource(R.string.pace_fast)
    "Extreme" -> stringResource(R.string.pace_extreme)
    else -> pace.label
}

/** AI log entries keep the English feature name (ai-proxy checks it too); this is the shown text. */
@Composable
fun aiFeatureLabel(feature: String): String = when (feature) {
    "Food scan" -> stringResource(R.string.ai_feature_scan)
    "Manual entry" -> stringResource(R.string.ai_feature_manual)
    "Analysis insights" -> stringResource(R.string.ai_feature_insights)
    else -> feature
}
