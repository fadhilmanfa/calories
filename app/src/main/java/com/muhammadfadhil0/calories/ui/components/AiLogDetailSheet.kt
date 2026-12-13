package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.data.AiLogEntry
import com.muhammadfadhil0.calories.data.loadLocalPhoto
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Everything recorded about one AI request, opened from the AI activity log. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiLogDetailSheet(log: AiLogEntry, onDismiss: () -> Unit) {
    val photo by produceState<ImageBitmap?>(null, log.photoPath) {
        val path = log.photoPath ?: return@produceState
        value = withContext(Dispatchers.IO) { loadLocalPhoto(path) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            AiLogDetailBody(log, photo)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ColumnScope.AiLogDetailBody(log: AiLogEntry, photo: ImageBitmap?) {
    if (log.photoPath != null) {
        Surface(
            modifier = Modifier.fillMaxWidth().height(200.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            if (photo != null) {
                Image(bitmap = photo, contentDescription = stringResource(R.string.ailog_photo_sent), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(16.dp))
    }
    Text(aiFeatureLabel(log.feature), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
    Text(
        text = stringResource(if (log.success) R.string.ailog_success else R.string.ailog_failed),
        style = MaterialTheme.typography.titleMedium,
        color = if (log.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    )
    Spacer(Modifier.height(12.dp))

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DetailRow(stringResource(R.string.notif_time), SimpleDateFormat("EEE, d MMM yyyy · HH:mm:ss", Locale.getDefault()).format(Date(log.startedAt)))
        DetailRow(stringResource(R.string.pace_duration), formatDuration(log.durationMs))
        DetailRow("Provider", log.provider)
        DetailRow("Model", log.model)
    }

    log.error?.let {
        Spacer(Modifier.height(12.dp))
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }

    Spacer(Modifier.height(16.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    CodeBlock(stringResource(R.string.ailog_response), prettyJson(log.response).ifBlank { stringResource(R.string.ailog_empty_value) })
    CodeBlock(stringResource(R.string.ailog_request), log.request)
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.35f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(0.65f))
    }
}

/** Raw text the user can select and copy; scrolls sideways so JSON lines keep their shape. */
@Composable
private fun CodeBlock(title: String, text: String) {
    Spacer(Modifier.height(12.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    Spacer(Modifier.height(8.dp))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        SelectionContainer {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)
            )
        }
    }
}

fun formatDuration(ms: Long): String = if (ms < 1000) "$ms ms" else String.format(Locale.US, "%.1f s", ms / 1000.0)

// Responses may be bare JSON or "HTTP 200\n{...}"; indent the JSON part when it parses, else show as-is.
private fun prettyJson(text: String): String {
    val start = text.indexOfFirst { it == '{' || it == '[' }
    if (start < 0) return text
    val json = text.substring(start).trim()
    val pretty = runCatching { if (json.startsWith("[")) JSONArray(json).toString(2) else JSONObject(json).toString(2) }.getOrNull()
        ?: return text
    return text.substring(0, start) + pretty
}

@Preview(showBackground = true)
@Composable
private fun AiLogDetailBodyPreview() {
    CaloriesTheme(dynamicColor = false) {
        Column(Modifier.padding(24.dp)) { AiLogDetailBody(SAMPLE_AI_LOG, photo = null) }
    }
}

// Only for @Preview.
val SAMPLE_AI_LOG = AiLogEntry(
    id = 1,
    startedAt = 1_765_360_020_000,
    durationMs = 4_210,
    feature = "Food scan",
    provider = "Claude",
    model = "claude-sonnet-5-5",
    success = true,
    request = "Anthropic Messages API\n\nUser:\n[photo 3000×4000]\nAnalyze this meal.",
    response = """{"is_food":true,"name":"Fried rice with egg","kcal":520,"protein_g":18,"carbs_g":68,"fat_g":19,"items":[]}""",
    error = null,
    photoPath = null
)
