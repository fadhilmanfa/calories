package com.muhammadfadhil0.calories.ui.components

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tampilan.AppLanguage
import com.muhammadfadhil0.calories.data.tampilan.appLanguage
import com.muhammadfadhil0.calories.data.tampilan.setAppLanguage
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/** Picks the app language (Display & preferences and Login); the screen redraws in it right away. */
@Composable
fun LanguageSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    ChoiceSheet(
        title = stringResource(R.string.language),
        value = appLanguage(context).name,
        options = AppLanguage.entries.map { it.name },
        onSave = { picked ->
            val language = AppLanguage.from(picked)
            if (activity != null && language != appLanguage(context)) setAppLanguage(activity, language)
        },
        onDismiss = onDismiss,
        label = { languageLabel(it) }
    )
}

@Preview(showBackground = true)
@Composable
private fun LanguageSheetPreview() {
    CaloriesTheme(dynamicColor = false) { LanguageSheet(onDismiss = {}) }
}
