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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.data.tampilan.THEME_OPTIONS
import com.muhammadfadhil0.calories.data.tampilan.TampilanRepository
import com.muhammadfadhil0.calories.ui.components.ChoiceSheet
import com.muhammadfadhil0.calories.ui.components.EditableValue
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.Value
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

@Composable
fun Tampilan(onBack: () -> Unit, modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    val repo = TampilanRepository(LocalContext.current)
    var theme by remember { mutableStateOf(repo.theme) }
    var pickingTheme by remember { mutableStateOf(false) }

    if (pickingTheme) ChoiceSheet("Theme", theme, THEME_OPTIONS, { theme = it; repo.theme = it }, { pickingTheme = false })

    SettingsSubPage("Display & preferences", onBack, modifier, topPadding, bottomPadding) {
        Section("Preferences") {
            InfoRow("Units") { Value("Metric") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Theme", onClick = { pickingTheme = true }) { EditableValue(theme) }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TampilanPreview() {
    CaloriesTheme(dynamicColor = false) { Tampilan(onBack = {}) }
}
