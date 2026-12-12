package com.muhammadfadhil0.calories.ui.pages.ai

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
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
import com.muhammadfadhil0.calories.ui.components.RewardedAdSheet
import com.muhammadfadhil0.calories.ui.components.rememberProPurchase
import com.muhammadfadhil0.calories.ui.components.EditableValue
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.TextSheet
import com.muhammadfadhil0.calories.ui.components.Value
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch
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
    var planMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val purchase = rememberProPurchase()
    var showAdSheet by remember { mutableStateOf(false) }
    if (showAdSheet) RewardedAdSheet(
        onCredit = { showAdSheet = false; planMessage = "You got a free scan." },
        onDismiss = { showAdSheet = false }
    )
    LaunchedEffect(Unit) { runCatching { plans.refreshEntitlement() } }

    when (editing) {
        "Plan" -> ChoiceSheet("Plan", plan?.label ?: "", AiPlan.entries.map { it.label }, { label ->
            val chosen = AiPlan.entries.first { it.label == label }
            // Pro must be paid for first; the plan switches once the payment is confirmed.
            if (chosen == AiPlan.PRO && entitlement?.proActive != true) {
                purchase.start()
            } else {
                plans.plan = chosen
                planMessage = null
            }
        }, closeSheet)
        "Voucher" -> TextSheet(
            title = "Redeem voucher", value = "", placeholder = "Voucher code",
            hint = "Pro is added for the voucher's number of days.", secret = false,
            onSave = { code -> scope.launch { planMessage = plans.redeemVoucher(code).message } },
            onDismiss = closeSheet, isValid = { it.length >= 4 }
        )
        "API key" -> TextSheet(
            title = "API key", value = apiKey, placeholder = "Paste your API key",
            hint = "Stored only on this device. Leave empty to remove.", secret = true,
            onSave = { apiKey = it; settings.apiKey = it }, onDismiss = closeSheet
        )
        "Provider" -> ChoiceSheet("Provider", provider, listOf("Claude", "Gemini", "OpenAI", "OpenRouter", "Custom"), { selected ->
            settings.selectProvider(selected)
            provider = settings.provider
            endpoint = settings.endpoint
        }, closeSheet)
        "Model" -> TextSheet(
            title = "Model", value = model,
            // Only Claude has a built-in default; other providers need a model name.
            placeholder = if (provider == "Claude") DEFAULT_MODEL else "Model name",
            hint = if (provider == "Claude") "Leave empty to use $DEFAULT_MODEL." else "Use a $provider model that accepts images.",
            secret = false,
            onSave = { model = it.trim(); settings.model = model }, onDismiss = closeSheet
        )
        "Endpoint" -> TextSheet(
            title = "Endpoint", value = endpoint, placeholder = "https://api.example.com/v1",
            hint = "Must start with http:// or https://", secret = false,
            onSave = { endpoint = it; settings.endpoint = it }, onDismiss = closeSheet,
            isValid = { it.isEmpty() || it.startsWith("https://") || it.startsWith("http://") }
        )
    }

    SettingsSubPage("AI & scan", onBack, modifier, topPadding, bottomPadding) {
        Section("Plan") {
            InfoRow("Plan", onClick = { editing = "Plan" }) { EditableValue(plan?.label ?: "Not chosen") }
            planStatus(plan, entitlement)?.let { status ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow("Status") { Value(status) }
            }
            if (plan == AiPlan.FREE) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow("Watch an ad for a free scan", onClick = { showAdSheet = true }) { Value("") }
            }
            if (entitlement?.proActive != true) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow("Buy Pro", onClick = purchase::start) {
                    Value(
                        when {
                            purchase.busy -> "Please wait…"
                            entitlement != null && entitlement.proPriceIdr > 0 ->
                                "${formatRupiah(entitlement.proPriceIdr)} / ${entitlement.proPeriodDays} days"
                            else -> ""
                        }
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Redeem voucher", onClick = { editing = "Voucher" }) { EditableValue("") }
            (purchase.message ?: planMessage)?.let {
                Text(text = it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Pro and Free use the server's key, so these rows only matter for your own key.
        if (plan == null || plan == AiPlan.BYOK) Section("Meal photo analysis") {
            // Only the last 4 characters are shown so the key isn't readable over the shoulder.
            InfoRow("API key", onClick = { editing = "API key" }) {
                EditableValue(if (apiKey.isEmpty()) "Not set" else "••••" + apiKey.takeLast(4))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Provider", onClick = { editing = "Provider" }) { EditableValue(provider) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Model", onClick = { editing = "Model" }) {
                EditableValue(text = model.ifEmpty { if (provider == "Claude") DEFAULT_MODEL else "Not set" }, modifier = Modifier.widthIn(max = 200.dp))
            }
            // Only a custom provider needs its own endpoint.
            if (provider == "Custom") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow("Endpoint", onClick = { editing = "Endpoint" }) {
                    EditableValue(text = endpoint.ifEmpty { "Not set" }, modifier = Modifier.widthIn(max = 200.dp))
                }
            }
        }
        Section("Scan") {
            InfoRow("Auto-capture") {
                Switch(checked = autoCapture, onCheckedChange = { autoCapture = it; settings.autoCapture = it })
            }
        }
        Section("Activity") {
            // Plain value, not EditableValue: this row opens a page rather than editing a setting.
            InfoRow("AI activity log", onClick = onOpenLog) { Value(logCount?.let { "$it entries" } ?: "") }
        }
    }
}

/** One line under the plan: when Pro ends, today's use, or Free credits. */
private fun planStatus(plan: AiPlan?, entitlement: AiEntitlement?): String? {
    if (entitlement == null) return null
    return when (plan) {
        AiPlan.PRO -> if (entitlement.proActive) {
            val until = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entitlement.proUntil!!))
            val source = when (entitlement.proSource) {
                "voucher" -> "Voucher"
                "payment" -> "Paid"
                else -> "Subscription"
            }
            "$source until $until · ${entitlement.usedToday}/${entitlement.proDailyLimit} today"
        } else "Ended"
        AiPlan.FREE -> "${entitlement.credits} free ${if (entitlement.credits == 1) "scan" else "scans"} left · " +
            "${entitlement.adsToday}/${entitlement.freeDailyAdLimit} ads today"
        else -> null
    }
}

@Preview(showBackground = true)
@Composable
private fun AiPreview() {
    CaloriesTheme(dynamicColor = false) { Ai(onBack = {}) }
}
