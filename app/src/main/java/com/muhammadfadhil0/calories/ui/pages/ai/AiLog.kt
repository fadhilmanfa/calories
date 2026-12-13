package com.muhammadfadhil0.calories.ui.pages.ai

import com.muhammadfadhil0.calories.ui.components.aiFeatureLabel
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.AiLogEntry
import com.muhammadfadhil0.calories.data.ai.aiLogs
import com.muhammadfadhil0.calories.data.ai.clearAiLogs
import com.muhammadfadhil0.calories.ui.components.AiLogDetailSheet
import com.muhammadfadhil0.calories.ui.components.SAMPLE_AI_LOG
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.formatDuration
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AiLog(onBack: () -> Unit, modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val logs = aiLogs()
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    logs?.firstOrNull { it.id == openId }?.let { AiLogDetailSheet(it, onDismiss = { openId = null }) }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text(stringResource(R.string.ailog_clear_title)) },
        text = { Text(pluralStringResource(R.plurals.ailog_clear_body, logs?.size ?: 0, logs?.size ?: 0)) },
        confirmButton = {
            TextButton(onClick = { confirmClear = false; scope.launch { clearAiLogs(context) } }) {
                Text(stringResource(R.string.ailog_clear), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.common_cancel)) } }
    )

    SettingsSubPage(stringResource(R.string.ai_log_title), onBack, modifier, topPadding, bottomPadding) {
        AiLogList(logs, onOpen = { openId = it.id }, onClear = { confirmClear = true })
    }
}

@Composable
private fun AiLogList(logs: List<AiLogEntry>?, onOpen: (AiLogEntry) -> Unit, onClear: () -> Unit) {
    when {
        logs == null -> Unit // first query is near-instant; no loader needed
        logs.isEmpty() -> Text(
            text = stringResource(R.string.ailog_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        else -> {
            // Newest first, grouped by calendar day.
            val today = stringResource(R.string.common_today)
            val yesterday = stringResource(R.string.common_yesterday)
            logs.groupBy { dayLabel(it.startedAt, today, yesterday) }.forEach { (day, dayLogs) ->
                Section(day) {
                    dayLogs.forEachIndexed { i, log ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        LogRow(log, onClick = { onOpen(log) })
                    }
                }
            }
            OutlinedButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.ailog_clear_log)) }
        }
    }
}

@Composable
private fun LogRow(log: AiLogEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = stringResource(R.string.common_show_details), onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(log.startedAt)),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(aiFeatureLabel(log.feature), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "${log.model} · ${formatDuration(log.durationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Icon(
            painter = painterResource(if (log.success) R.drawable.ic_check else R.drawable.ic_warning),
            contentDescription = stringResource(if (log.success) R.string.ailog_success else R.string.ailog_failed),
            tint = if (log.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun dayLabel(millis: Long, todayText: String, yesterdayText: String): String {
    val day = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance()
    fun sameDay(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return when {
        sameDay(day, today) -> todayText
        sameDay(day, yesterday) -> yesterdayText
        else -> SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()).format(day.time)
    }
}

@Preview(showBackground = true)
@Composable
private fun AiLogPreview() {
    CaloriesTheme(dynamicColor = false) {
        SettingsSubPage("AI activity log", onBack = {}) {
            AiLogList(
                logs = listOf(SAMPLE_AI_LOG, SAMPLE_AI_LOG.copy(id = 2, success = false, error = "Too many scans right now. Try again in a moment.")),
                onOpen = {},
                onClear = {}
            )
        }
    }
}
