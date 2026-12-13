package com.muhammadfadhil0.calories.ui.pages.tampilan

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tampilan.THEME_OPTIONS
import com.muhammadfadhil0.calories.data.tampilan.TampilanRepository
import com.muhammadfadhil0.calories.data.tampilan.appLanguage
import com.muhammadfadhil0.calories.ui.components.ChoiceSheet
import com.muhammadfadhil0.calories.ui.components.EditableValue
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.LanguageSheet
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.Value
import com.muhammadfadhil0.calories.ui.components.languageLabel
import com.muhammadfadhil0.calories.ui.components.themeLabel
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

@Composable
fun Tampilan(onBack: () -> Unit, modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val repo = TampilanRepository(context)
    var theme by remember { mutableStateOf(repo.theme) }
    var pickingTheme by remember { mutableStateOf(false) }
    var pickingLanguage by remember { mutableStateOf(false) }

    if (pickingTheme) ChoiceSheet(
        stringResource(R.string.display_theme), theme, THEME_OPTIONS, { theme = it; repo.theme = it }, { pickingTheme = false },
        label = { themeLabel(it) }
    )
    if (pickingLanguage) LanguageSheet(onDismiss = { pickingLanguage = false })

    SettingsSubPage(stringResource(R.string.display_title), onBack, modifier, topPadding, bottomPadding) {
        Section(stringResource(R.string.display_preferences)) {
            InfoRow(stringResource(R.string.language), onClick = { pickingLanguage = true }) {
                EditableValue(languageLabel(appLanguage(context).name))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.display_units)) { Value(stringResource(R.string.display_units_metric)) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.display_theme), onClick = { pickingTheme = true }) { EditableValue(themeLabel(theme)) }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TampilanPreview() {
    CaloriesTheme(dynamicColor = false) { Tampilan(onBack = {}) }
}

@Preview(showBackground = true, locale = "in")
@Composable
private fun TampilanIndonesianPreview() {
    CaloriesTheme(dynamicColor = false) { Tampilan(onBack = {}) }
}
