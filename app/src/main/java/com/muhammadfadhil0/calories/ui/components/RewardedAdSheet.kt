package com.muhammadfadhil0.calories.ui.components

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.data.ads.AdException
import com.muhammadfadhil0.calories.data.ads.RewardedAds
import com.muhammadfadhil0.calories.data.ai.AiPlanRepository
import com.muhammadfadhil0.calories.data.ai.rememberAiPlanState
import com.muhammadfadhil0.calories.data.billing.formatRupiah
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch

/** Free plan with no credits left: watch an ad for one scan, or buy Pro. [onCredit] runs once the credit arrived. */
@Composable
fun RewardedAdSheet(onCredit: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val repo = remember { AiPlanRepository(context) }
    val (_, entitlement) = rememberAiPlanState().value
    val purchase = rememberProPurchase()
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    RewardedAdSheetContent(
        adsToday = entitlement?.adsToday ?: 0,
        adLimit = entitlement?.freeDailyAdLimit ?: 0,
        price = entitlement?.proPriceIdr?.takeIf { it > 0 }?.let { "${formatRupiah(it)} / ${entitlement.proPeriodDays} days" },
        loading = loading || purchase.busy,
        message = error ?: purchase.message,
        onWatch = {
            if (activity != null && !loading) {
                loading = true
                error = null
                scope.launch {
                    try {
                        RewardedAds.watchForCredit(activity, repo)
                        onCredit()
                    } catch (e: AdException) {
                        error = e.message
                    } finally {
                        loading = false
                    }
                }
            }
        },
        onGoPro = purchase::start,
        onDismiss = onDismiss
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RewardedAdSheetContent(
    adsToday: Int,
    adLimit: Int,
    price: String?,
    loading: Boolean,
    message: String?,
    onWatch: () -> Unit,
    onGoPro: () -> Unit,
    onDismiss: () -> Unit
) {
    // Unknown limit (never fetched) still lets the user try; the server has the final say.
    val limitReached = adLimit in 1..adsToday
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Out of free scans",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Text(
                text = if (limitReached) {
                    "You've watched today's ads. Come back tomorrow, or go Pro for scans without ads."
                } else {
                    "Watch a short ad to get one free scan." + if (adLimit > 0) " ($adsToday of $adLimit today)" else ""
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            message?.let {
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(
                onClick = onWatch,
                enabled = !loading && !limitReached,
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape
            ) { Text(if (loading) "Please wait…" else "Watch ad") }
            OutlinedButton(onClick = onGoPro, enabled = !loading, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
                Text(if (price != null) "Go Pro · $price" else "Go Pro")
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RewardedAdSheetPreview() {
    CaloriesTheme(dynamicColor = false) {
        RewardedAdSheetContent(
            adsToday = 2, adLimit = 5, price = "Rp25.000 / 30 days", loading = false, message = null,
            onWatch = {}, onGoPro = {}, onDismiss = {}
        )
    }
}
