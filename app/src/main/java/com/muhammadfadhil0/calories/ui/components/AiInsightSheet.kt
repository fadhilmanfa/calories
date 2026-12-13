package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.ai.AiInsight
import com.muhammadfadhil0.calories.data.ai.SavedInsight
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the AI recommendations sheet shows. */
sealed interface AiInsightSheetState {
    data object Consent : AiInsightSheetState
    data object Loading : AiInsightSheetState
    /** [isStale]: the food log or goals changed after this answer was made. */
    data class Result(val saved: SavedInsight, val isStale: Boolean) : AiInsightSheetState
    data class Error(val message: String) : AiInsightSheetState
}

/**
 * Asks before sending the food log to the AI, then shows the wait and the answer in the same sheet.
 * [periodWord] is "day", "week" or "month"; [aiTarget] names the provider and model from Profile.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiInsightSheet(
    state: AiInsightSheetState,
    periodWord: String,
    aiTarget: String,
    onAllow: (dontAskAgain: Boolean) -> Unit,
    onRegenerate: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        AiInsightSheetContent(state, periodWord, aiTarget, onAllow, onRegenerate, onDismiss)
    }
}

@Composable
private fun AiInsightSheetContent(
    state: AiInsightSheetState,
    periodWord: String,
    aiTarget: String,
    onAllow: (dontAskAgain: Boolean) -> Unit,
    onRegenerate: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        when (state) {
            AiInsightSheetState.Consent -> ConsentBody(periodWord, aiTarget, onAllow, onDismiss)
            AiInsightSheetState.Loading -> LoadingBody(periodWord)
            is AiInsightSheetState.Result -> ResultBody(state, periodWord, onRegenerate, onDismiss)
            is AiInsightSheetState.Error -> ErrorBody(state.message, onRegenerate, onDismiss)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center
    )
}

@Composable
private fun ConsentBody(
    periodWord: String,
    aiTarget: String,
    onAllow: (dontAskAgain: Boolean) -> Unit,
    onCancel: () -> Unit
) {
    var dontAskAgain by remember { mutableStateOf(false) }
    SheetTitle(stringResource(R.string.insight_consent_title))
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.insight_consent_body, periodWord, aiTarget),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(16.dp))
    InfoRow(R.drawable.ic_restaurant, stringResource(R.string.analysis_food_log), stringResource(R.string.insight_consent_food, periodWord))
    InfoRow(R.drawable.ic_bar_chart, stringResource(R.string.insight_consent_goals), stringResource(R.string.insight_consent_goals_body))
    InfoRow(R.drawable.ic_account_box, stringResource(R.string.insight_consent_body_title), stringResource(R.string.insight_consent_body_body))
    InfoRow(R.drawable.ic_photo_camera, stringResource(R.string.insight_consent_no_photos), stringResource(R.string.insight_consent_no_photos_body))
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = dontAskAgain, role = Role.Checkbox, onValueChange = { dontAskAgain = it }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = dontAskAgain, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.insight_dont_ask), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = { onAllow(dontAskAgain) }, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
        Text(stringResource(R.string.insight_allow))
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
        Text(stringResource(R.string.common_cancel))
    }
}

@Composable
private fun InfoRow(@DrawableRes icon: Int, title: String, description: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Same icon badge as the scan tips sheet.
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(40.dp)) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(10.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LoadingBody(periodWord: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppLoader()
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.insight_analyzing, periodWord),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.insight_can_close),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ResultBody(
    state: AiInsightSheetState.Result,
    periodWord: String,
    onRegenerate: () -> Unit,
    onClose: () -> Unit
) {
    val insight = state.saved.insight
    val generated = remember(state.saved.createdAt) {
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(state.saved.createdAt))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            painter = painterResource(R.drawable.ic_spark),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = stringResource(R.string.insight_result_title, periodWord),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
    Text(
        text = stringResource(R.string.insight_generated, generated),
        // Icon (24dp) + gap (8dp), so it lines up with the title text, not the icon.
        modifier = Modifier.padding(start = 32.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    if (state.isStale) {
        Spacer(Modifier.height(12.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_info),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = stringResource(R.string.insight_stale),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }

    if (insight.summary.isNotEmpty()) {
        Spacer(Modifier.height(16.dp))
        Text(insight.summary, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }

    if (insight.highlights.isNotEmpty()) {
        Spacer(Modifier.height(20.dp))
        SectionLabel(stringResource(R.string.analysis_highlights))
        insight.highlights.forEach { (title, detail) ->
            Spacer(Modifier.height(8.dp))
            Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    if (detail.isNotEmpty()) {
                        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (insight.suggestions.isNotEmpty()) {
        Spacer(Modifier.height(20.dp))
        SectionLabel(stringResource(R.string.insight_try_this))
        insight.suggestions.forEach { suggestion ->
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(suggestion, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }

    Spacer(Modifier.height(16.dp))
    Text(
        text = stringResource(R.string.insight_disclaimer),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(16.dp))
    // A fresh answer costs tokens, so Regenerate is the main action only when the log changed.
    if (state.isStale) {
        Button(onClick = onRegenerate, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(stringResource(R.string.insight_regenerate)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(stringResource(R.string.common_close)) }
    } else {
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(stringResource(R.string.common_done)) }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = onRegenerate, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(stringResource(R.string.insight_regenerate)) }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun ErrorBody(message: String, onRetry: () -> Unit, onClose: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(40.dp)
        )
    }
    Spacer(Modifier.height(12.dp))
    SheetTitle(stringResource(R.string.insight_error_title))
    Spacer(Modifier.height(8.dp))
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(20.dp))
    Button(onClick = onRetry, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(stringResource(R.string.common_try_again)) }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(stringResource(R.string.common_close)) }
}

// ---------- Previews ----------

private val SAMPLE_INSIGHT = SavedInsight(
    insight = AiInsight(
        summary = "You averaged 1,920 kcal on the 5 days you logged, close to your 2,000 kcal goal, but protein stayed under target.",
        highlights = listOf(
            "Weekend spike" to "Saturday, 12 Dec reached 2,650 kcal, mostly from a late fried-rice dinner.",
            "Skipped breakfasts" to "No breakfast on Tuesday and Wednesday, followed by your two biggest lunches."
        ),
        suggestions = listOf(
            "Add an egg or tempeh to breakfast to reach about 25 g protein before noon.",
            "Plan a lighter Saturday dinner, like grilled chicken with vegetables.",
            "Log every meal for a full week so the next analysis is more reliable."
        )
    ),
    createdAt = 1_796_900_000_000,
    dataHash = ""
)

@Composable
private fun PreviewFor(state: AiInsightSheetState) {
    CaloriesTheme(dynamicColor = false) {
        Surface {
            AiInsightSheetContent(state, "week", "Claude · claude-opus-5-5", {}, {}, {})
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AiInsightConsentPreview() = PreviewFor(AiInsightSheetState.Consent)

@Preview(showBackground = true)
@Composable
private fun AiInsightLoadingPreview() = PreviewFor(AiInsightSheetState.Loading)

@Preview(showBackground = true, heightDp = 1000)
@Composable
private fun AiInsightResultPreview() = PreviewFor(AiInsightSheetState.Result(SAMPLE_INSIGHT, isStale = true))

@Preview(showBackground = true)
@Composable
private fun AiInsightErrorPreview() = PreviewFor(AiInsightSheetState.Error("Your API key was rejected. Check it in Profile."))
