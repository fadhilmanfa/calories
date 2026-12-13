package com.muhammadfadhil0.calories.ui.pages.tampilan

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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.BuildConfig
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
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val openPrivacy: (() -> Unit)? = if (PRIVACY_POLICY_URL.isEmpty()) null else ({
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)))
    })
    SettingsSubPage("About", onBack, modifier, topPadding, bottomPadding) {
        Section("Calories") {
            InfoRow("Version") { Value(BuildConfig.VERSION_NAME) }
            InfoRow("Check for updates", onClick = if (checking) null else ({
                checking = true
                scope.launch {
                    status = when (UpdateChecker.check(context, manual = true)) {
                        // The sheet opens on its own; the row just says why.
                        UpdateChecker.Result.AVAILABLE -> "Update available"
                        UpdateChecker.Result.UP_TO_DATE -> "Up to date"
                        UpdateChecker.Result.FAILED -> "Couldn't check, try again"
                    }
                    checking = false
                }
            })) { Value(if (checking) "Checking…" else status) }
            InfoRow("Privacy policy", onClick = openPrivacy) {
                Value(if (PRIVACY_POLICY_URL.isEmpty()) "Not published yet" else "Open")
            }
        }
    }
}

// TODO: set the published policy URL. Left empty on purpose instead of inventing one.
private const val PRIVACY_POLICY_URL = ""

@Preview(showBackground = true)
@Composable
private fun TentangPreview() {
    CaloriesTheme(dynamicColor = false) { Tentang(onBack = {}) }
}
