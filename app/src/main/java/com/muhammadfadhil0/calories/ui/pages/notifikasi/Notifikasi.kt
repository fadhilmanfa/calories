package com.muhammadfadhil0.calories.ui.pages.notifikasi

import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.notifikasi.NotifikasiRepository
import com.muhammadfadhil0.calories.data.notifikasi.WeighInReminder
import com.muhammadfadhil0.calories.ui.components.ChoiceSheet
import com.muhammadfadhil0.calories.ui.components.EditableValue
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.TimeSheet
import com.muhammadfadhil0.calories.ui.components.formatTimeOfDay
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun Notifikasi(onBack: () -> Unit, modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val repo = remember { NotifikasiRepository(context) }
    var enabled by remember { mutableStateOf(repo.weighInReminder) }
    var day by remember { mutableStateOf(repo.weighInDay) }
    var time by remember { mutableStateOf(repo.weighInTime) }
    var editing by remember { mutableStateOf<String?>(null) }
    // Re-read on resume: the user may have allowed notifications in system settings meanwhile.
    var canPost by remember { mutableStateOf(WeighInReminder.canPost(context)) }
    LifecycleResumeEffect(Unit) {
        canPost = WeighInReminder.canPost(context)
        onPauseOrDispose { }
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        canPost = WeighInReminder.canPost(context)
    }
    // Android 13+ shows the system prompt (until it's denied twice); otherwise only system settings can turn it on.
    val allow = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canPost) {
            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )
        }
    }
    val days = DayOfWeek.entries.associateBy { it.getDisplayName(TextStyle.FULL, Locale.getDefault()) }

    when (editing) {
        "Day" -> ChoiceSheet(stringResource(R.string.notif_day), day.getDisplayName(TextStyle.FULL, Locale.getDefault()), days.keys.toList(), {
            day = days.getValue(it)
            repo.weighInDay = day
        }, { editing = null })
        "Time" -> TimeSheet(stringResource(R.string.notif_time), time, { time = it; repo.weighInTime = it }, { editing = null })
    }

    SettingsSubPage(stringResource(R.string.notif_title), onBack, modifier, topPadding, bottomPadding) {
        if (enabled && !canPost) NotificationsOffCard(onAllow = allow)
        Section(stringResource(R.string.notif_weigh_in_reminder)) {
            InfoRow(stringResource(R.string.notif_weekly_reminder), icon = R.drawable.ic_notifications) {
                Switch(checked = enabled, onCheckedChange = {
                    enabled = it
                    repo.weighInReminder = it
                    if (it && !canPost) allow()
                })
            }
            if (enabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow(stringResource(R.string.notif_day), onClick = { editing = "Day" }, icon = R.drawable.ic_calendar) {
                    EditableValue(day.getDisplayName(TextStyle.FULL, Locale.getDefault()))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow(stringResource(R.string.notif_time), onClick = { editing = "Time" }, icon = R.drawable.ic_schedule) {
                    EditableValue(formatTimeOfDay(context, time))
                }
            }
            Text(
                text = stringResource(R.string.notif_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

// Same card look as Section, but centred: it's a call to action, not a settings list.
@Composable
private fun NotificationsOffCard(onAllow: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.notif_off_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.notif_off_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(onClick = onAllow, shape = CircleShape, modifier = Modifier.padding(top = 4.dp)) {
                Text(stringResource(R.string.notif_allow))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun NotificationsOffCardPreview() {
    CaloriesTheme(dynamicColor = false) { NotificationsOffCard(onAllow = {}) }
}

@Preview(showBackground = true)
@Composable
private fun NotifikasiPreview() {
    CaloriesTheme(dynamicColor = false) { Notifikasi(onBack = {}) }
}
