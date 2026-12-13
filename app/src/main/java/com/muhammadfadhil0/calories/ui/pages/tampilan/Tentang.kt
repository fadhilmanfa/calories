package com.muhammadfadhil0.calories.ui.pages.tampilan

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.BuildConfig
import com.muhammadfadhil0.calories.data.tampilan.isIndonesian
import com.muhammadfadhil0.calories.data.update.UpdateChecker
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.Value
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch

// Lives next to Tampilan because it is a tiny read-only page.
@Composable
fun Tentang(onBack: () -> Unit, modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val openPrivacy: () -> Unit = {
        // The page shows English or Indonesian; ask for the app's language.
        val lang = if (isIndonesian(context)) "id" else "en"
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$PRIVACY_POLICY_URL?lang=$lang")))
    }
    SettingsSubPage(stringResource(R.string.about_title), onBack, modifier, topPadding, bottomPadding) {
        Section("Calories") {
            InfoRow(stringResource(R.string.about_version)) { Value(BuildConfig.VERSION_NAME) }
            InfoRow(stringResource(R.string.about_check_updates), onClick = if (checking) null else ({
                checking = true
                scope.launch {
                    status = when (UpdateChecker.check(context, manual = true)) {
                        // The sheet opens on its own; the row just says why.
                        UpdateChecker.Result.AVAILABLE -> resources.getString(R.string.about_update_available)
                        UpdateChecker.Result.UP_TO_DATE -> resources.getString(R.string.about_up_to_date)
                        UpdateChecker.Result.FAILED -> resources.getString(R.string.about_check_failed)
                    }
                    checking = false
                }
            })) { Value(if (checking) stringResource(R.string.about_checking) else status) }
            InfoRow(stringResource(R.string.about_privacy), onClick = openPrivacy) {
                Value(stringResource(R.string.common_open))
            }
        }
    }
}

// GitHub Pages, served from docs/privacy in this repo.
private const val PRIVACY_POLICY_URL = "https://fadhilmanfa.github.io/calories/privacy/"

@Preview(showBackground = true)
@Composable
private fun TentangPreview() {
    CaloriesTheme(dynamicColor = false) { Tentang(onBack = {}) }
}
