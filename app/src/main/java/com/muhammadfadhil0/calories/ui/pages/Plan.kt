package com.muhammadfadhil0.calories.ui.pages

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.ai.AiPlan
import com.muhammadfadhil0.calories.data.ai.AiPlanRepository
import com.muhammadfadhil0.calories.data.ai.rememberAiPlanState
import com.muhammadfadhil0.calories.data.billing.formatRupiah
import com.muhammadfadhil0.calories.ui.components.TextSheet
import com.muhammadfadhil0.calories.ui.components.rememberProPurchase
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch

/** Shown after Welcome, and again when Pro ends: how AI scans are paid for. */
@Composable
fun Plan(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = remember { AiPlanRepository(context) }
    val (_, entitlement) = rememberAiPlanState().value
    val proActive = entitlement?.proActive == true
    var selected by rememberSaveable { mutableStateOf(AiPlan.PRO) }
    var voucherOpen by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val purchase = rememberProPurchase()

    // Pro may already be active (voucher on another phone); offline just keeps the cached value.
    LaunchedEffect(Unit) { runCatching { repo.refreshEntitlement() } }

    if (voucherOpen) TextSheet(
        title = "Redeem voucher", value = "", placeholder = "Voucher code",
        hint = "Pro is added for the voucher's number of days.", secret = false,
        onSave = { code ->
            scope.launch { message = repo.redeemVoucher(code).message }
        },
        onDismiss = { voucherOpen = false },
        isValid = { it.length >= 4 }
    )

    PlanContent(
        selected = selected,
        onSelect = { selected = it },
        proActive = proActive,
        proDailyLimit = entitlement?.proDailyLimit?.takeIf { it > 0 },
        proPrice = entitlement?.proPriceIdr?.takeIf { it > 0 }?.let { "${formatRupiah(it)} for ${entitlement.proPeriodDays} days" },
        busy = purchase.busy,
        message = purchase.message ?: message,
        onRedeem = { voucherOpen = true },
        // Pro not active yet: pay first; the gate moves on by itself once the server confirms it.
        onContinue = { if (selected == AiPlan.PRO && !proActive) purchase.start() else repo.plan = selected },
        modifier = modifier
    )
}

@Composable
private fun PlanContent(
    selected: AiPlan,
    onSelect: (AiPlan) -> Unit,
    proActive: Boolean,
    proDailyLimit: Int?,
    proPrice: String?,
    busy: Boolean,
    message: String?,
    onRedeem: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val paying = selected == AiPlan.PRO && !proActive
    Column(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Choose your plan",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PlanCard(
                    title = if (proActive) "Pro · active" else "Pro",
                    selected = selected == AiPlan.PRO,
                    onClick = { onSelect(AiPlan.PRO) },
                    benefits = listOfNotNull(
                        R.drawable.ic_photo_camera to "AI meal scans from a photo",
                        R.drawable.ic_spark to "AI insights on your eating",
                        R.drawable.ic_key to "No API key needed",
                        proDailyLimit?.let { R.drawable.ic_bar_chart to "Up to $it AI requests a day" },
                        R.drawable.ic_payments to "Pay with QRIS, e-wallet or bank transfer"
                    )
                )
                PlanCard(
                    title = "Use my own API key",
                    selected = selected == AiPlan.BYOK,
                    onClick = { onSelect(AiPlan.BYOK) }
                )
            }
        }
        // Kept outside the scroll so the way forward is always visible.
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            Button(onClick = onContinue, enabled = !busy, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
                Text(
                    when {
                        busy -> "Please wait…"
                        paying -> proPrice?.let { "Pay $it" } ?: "Pay with Midtrans"
                        else -> "Continue"
                    }
                )
            }
            TextButton(onClick = onRedeem, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Have a voucher?") }
        }
    }
}

@Composable
private fun PlanCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    benefits: List<Pair<Int, String>> = emptyList()
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = if (benefits.isEmpty()) Alignment.CenterVertically else Alignment.Top
        ) {
            RadioButton(selected = selected, onClick = null)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                benefits.forEach { (icon, text) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            painter = painterResource(icon),
                            contentDescription = null, // the text next to it says the same
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PlanPreview() {
    CaloriesTheme(dynamicColor = false) {
        PlanContent(
            selected = AiPlan.PRO, onSelect = {}, proActive = false, proDailyLimit = 50,
            proPrice = "Rp25.000 for 30 days", busy = false, message = null,
            onRedeem = {}, onContinue = {}
        )
    }
}
