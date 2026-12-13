package com.muhammadfadhil0.calories.ui.pages.ai

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.muhammadfadhil0.calories.ui.components.providerLabel
import com.muhammadfadhil0.calories.ui.components.aiPlanLabel
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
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
import com.muhammadfadhil0.calories.data.ai.AiEntitlement
import com.muhammadfadhil0.calories.data.ai.AiPlan
import com.muhammadfadhil0.calories.data.ai.AiPlanRepository
import com.muhammadfadhil0.calories.data.ai.AiSettings
import com.muhammadfadhil0.calories.data.ai.rememberAiPlanState
import com.muhammadfadhil0.calories.data.ai.DEFAULT_MODEL
import com.muhammadfadhil0.calories.data.ai.aiLogs
import com.muhammadfadhil0.calories.data.billing.formatRupiah
import com.muhammadfadhil0.calories.ui.components.ChoiceSheet
import com.muhammadfadhil0.calories.ui.components.rememberProPurchase
import com.muhammadfadhil0.calories.ui.components.EditableValue
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.TextSheet
import com.muhammadfadhil0.calories.ui.components.VoucherCodeSheet
import com.muhammadfadhil0.calories.ui.components.Value
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import java.text.DateFormat
import java.util.Date

@Composable
fun Ai(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    onOpenLog: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings = AiSettings(context)
    val logCount = aiLogs()?.size
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var provider by remember { mutableStateOf(settings.provider) }
    var endpoint by remember { mutableStateOf(settings.endpoint) }
    var model by remember { mutableStateOf(settings.model) }
    var autoCapture by remember { mutableStateOf(settings.autoCapture) }
    // Label of the row being edited; null means no sheet is open.
    var editing by remember { mutableStateOf<String?>(null) }
    val closeSheet = { editing = null }
    val plans = remember { AiPlanRepository(context) }
    val (plan, entitlement) = rememberAiPlanState().value
    val purchase = rememberProPurchase()
    LaunchedEffect(Unit) { runCatching { plans.refreshEntitlement() } }

    when (editing) {
        "Plan" -> ChoiceSheet(stringResource(R.string.ai_plan), plan?.id ?: "", AiPlan.choices.map { it.id }, { id ->
            val chosen = AiPlan.choices.first { it.id == id }
            // Pro must be paid for first; the plan switches once the payment is confirmed.
            if (chosen == AiPlan.PRO && entitlement?.proActive != true) {
                purchase.start()
            } else {
                plans.plan = chosen
            }
        }, closeSheet, label = { id -> AiPlan.from(id)?.let { aiPlanLabel(it) } ?: id })
        "Voucher" -> VoucherCodeSheet(
            onRedeem = plans::redeemVoucher,
            onSuccess = closeSheet,
            onDismiss = closeSheet
        )
        "API key" -> TextSheet(
            title = "API key", value = apiKey, placeholder = stringResource(R.string.ai_key_placeholder),
            hint = stringResource(R.string.ai_key_hint), secret = true,
            onSave = { apiKey = it; settings.apiKey = it }, onDismiss = closeSheet
        )
        "Provider" -> ChoiceSheet("Provider", provider, listOf("Claude", "Gemini", "OpenAI", "OpenRouter", "Custom"), { selected ->
            settings.selectProvider(selected)
            provider = settings.provider
            endpoint = settings.endpoint
        }, closeSheet, label = { providerLabel(it) })
        "Model" -> TextSheet(
            title = "Model", value = model,
            // Only Claude has a built-in default; other providers need a model name.
            placeholder = if (provider == "Claude") DEFAULT_MODEL else stringResource(R.string.ai_model_placeholder),
            hint = if (provider == "Claude") stringResource(R.string.ai_model_hint_default, DEFAULT_MODEL)
            else stringResource(R.string.ai_model_hint_images, providerLabel(provider)),
            secret = false,
            onSave = { model = it.trim(); settings.model = model }, onDismiss = closeSheet
        )
        "Endpoint" -> TextSheet(
            title = "Endpoint", value = endpoint, placeholder = "https://api.example.com/v1",
            hint = stringResource(R.string.ai_endpoint_hint), secret = false,
            onSave = { endpoint = it; settings.endpoint = it }, onDismiss = closeSheet,
            isValid = { it.isEmpty() || it.startsWith("https://") || it.startsWith("http://") }
        )
    }

    SettingsSubPage(stringResource(R.string.ai_title), onBack, modifier, topPadding, bottomPadding) {
        Section(stringResource(R.string.ai_plan)) {
            InfoRow(stringResource(R.string.ai_plan), onClick = { editing = "Plan" }) {
                EditableValue(plan?.let { aiPlanLabel(it) } ?: stringResource(R.string.ai_plan_not_chosen))
            }
            planStatus(plan, entitlement)?.let { status ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow(stringResource(R.string.ai_status)) { Value(status) }
            }
            if (plan == AiPlan.PRO && entitlement?.proActive == true && entitlement.proDailyLimit > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Scans, manual entries and insights share one limit over the last 24 hours.
                val remaining = (entitlement.proDailyLimit - entitlement.usedToday).coerceAtLeast(0)
                InfoRow(stringResource(R.string.ai_remaining_today)) { Value(stringResource(R.string.ai_remaining_of, remaining, entitlement.proDailyLimit)) }
            }
            if (entitlement?.proActive != true) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow(stringResource(R.string.ai_buy_pro), onClick = purchase::start) {
                    Value(
                        when {
                            purchase.busy -> stringResource(R.string.common_please_wait)
                            entitlement != null && entitlement.proPriceIdr > 0 ->
                                pluralStringResource(R.plurals.ai_price_per_days, entitlement.proPeriodDays, formatRupiah(entitlement.proPriceIdr), entitlement.proPeriodDays)
                            else -> ""
                        }
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow(stringResource(R.string.ai_redeem_voucher), onClick = { editing = "Voucher" }) { EditableValue("") }
            purchase.message?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Pro and Free use the server's key, so these rows only matter for your own key.
        if (plan == null || plan == AiPlan.BYOK) Section(stringResource(R.string.ai_meal_photo_analysis)) {
            // Only the last 4 characters are shown so the key isn't readable over the shoulder.
            InfoRow("API key", onClick = { editing = "API key" }) {
                EditableValue(if (apiKey.isEmpty()) stringResource(R.string.common_not_set) else "••••" + apiKey.takeLast(4))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Provider", onClick = { editing = "Provider" }) { EditableValue(providerLabel(provider)) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Model", onClick = { editing = "Model" }) {
                EditableValue(text = model.ifEmpty { if (provider == "Claude") DEFAULT_MODEL else stringResource(R.string.common_not_set) }, modifier = Modifier.widthIn(max = 200.dp))
            }
            // Only a custom provider needs its own endpoint.
            if (provider == "Custom") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow("Endpoint", onClick = { editing = "Endpoint" }) {
                    EditableValue(text = endpoint.ifEmpty { stringResource(R.string.common_not_set) }, modifier = Modifier.widthIn(max = 200.dp))
                }
            }
        }
        Section(stringResource(R.string.ai_scan)) {
            InfoRow(stringResource(R.string.ai_auto_capture)) {
                Switch(checked = autoCapture, onCheckedChange = { autoCapture = it; settings.autoCapture = it })
            }
        }
        Section(stringResource(R.string.ai_activity)) {
            // Plain value, not EditableValue: this row opens a page rather than editing a setting.
            InfoRow(stringResource(R.string.ai_log_title), onClick = onOpenLog) {
                Value(logCount?.let { pluralStringResource(R.plurals.ai_log_entries, it, it) } ?: "")
            }
        }
    }
}

/** One line under the plan: where Pro comes from and when it ends. */
@Composable
private fun planStatus(plan: AiPlan?, entitlement: AiEntitlement?): String? {
    if (entitlement == null) return null
    return when (plan) {
        AiPlan.PRO -> if (entitlement.proActive) {
            val until = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entitlement.proUntil!!))
            val source = when (entitlement.proSource) {
                "voucher" -> stringResource(R.string.ai_source_voucher)
                "payment" -> stringResource(R.string.ai_source_paid)
                else -> stringResource(R.string.ai_source_subscription)
            }
            stringResource(R.string.ai_source_until, source, until)
        } else stringResource(R.string.ai_pro_ended)
        else -> null
    }
}

@Preview(showBackground = true)
@Composable
private fun AiPreview() {
    CaloriesTheme(dynamicColor = false) { Ai(onBack = {}) }
}
