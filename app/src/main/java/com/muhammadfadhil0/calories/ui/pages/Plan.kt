package com.muhammadfadhil0.calories.ui.pages

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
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
import com.muhammadfadhil0.calories.ui.components.VoucherCodeSheet
import com.muhammadfadhil0.calories.ui.components.rememberProPurchase
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/** Shown after signing in, and when an AI feature is used without a usable plan: how AI is paid for. */
@Composable
fun Plan(modifier: Modifier = Modifier, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val repo = remember { AiPlanRepository(context) }
    val (_, entitlement) = rememberAiPlanState().value
    val proActive = entitlement?.proActive == true
    var selected by rememberSaveable { mutableStateOf(AiPlan.PRO) }
    var voucherOpen by rememberSaveable { mutableStateOf(false) }
    val purchase = rememberProPurchase()

    // Pro may already be active (voucher on another phone); offline just keeps the cached value.
    LaunchedEffect(Unit) { runCatching { repo.refreshEntitlement() } }

    if (voucherOpen) VoucherCodeSheet(
        onRedeem = repo::redeemVoucher,
        onSuccess = { voucherOpen = false },
        onDismiss = { voucherOpen = false }
    )

    PlanContent(
        selected = selected,
        onSelect = { selected = it },
        proActive = proActive,
        proDailyLimit = entitlement?.proDailyLimit?.takeIf { it > 0 },
        proPrice = entitlement?.proPriceIdr?.takeIf { it > 0 }?.let {
            pluralStringResource(R.plurals.plan_price_for_days, entitlement.proPeriodDays, formatRupiah(it), entitlement.proPeriodDays)
        },
        busy = purchase.busy,
        message = purchase.message,
        onRedeem = { voucherOpen = true },
        // Pro not active yet: pay first; the gate moves on by itself once the server confirms it.
        onContinue = { if (selected == AiPlan.PRO && !proActive) purchase.start() else repo.plan = selected },
        onBack = onBack,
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
    onBack: (() -> Unit)?,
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
                text = stringResource(R.string.plan_choose),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PlanCard(
                    title = if (proActive) stringResource(R.string.plan_pro_active) else "Pro",
                    selected = selected == AiPlan.PRO,
                    onClick = { onSelect(AiPlan.PRO) },
                    benefits = listOfNotNull(
                        R.drawable.ic_photo_camera to stringResource(R.string.plan_benefit_scan),
                        R.drawable.ic_spark to stringResource(R.string.plan_benefit_insights),
                        R.drawable.ic_key to stringResource(R.string.plan_benefit_no_key),
                        proDailyLimit?.let { R.drawable.ic_bar_chart to stringResource(R.string.plan_benefit_limit, it) },
                        R.drawable.ic_payments to stringResource(R.string.plan_benefit_pay)
                    )
                )
                PlanCard(
                    title = stringResource(R.string.plan_byok),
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
                        busy -> stringResource(R.string.common_please_wait)
                        paying -> proPrice?.let { stringResource(R.string.plan_pay_price, it) } ?: stringResource(R.string.plan_pay_midtrans)
                        else -> stringResource(R.string.common_continue)
                    }
                )
            }
            TextButton(onClick = onRedeem, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_have_voucher)) }
            // The app works without AI, so choosing can wait; AI features bring the user back here.
            onBack?.let { TextButton(onClick = it, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.plan_not_now)) } }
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
            onRedeem = {}, onContinue = {}, onBack = {}
        )
    }
}
