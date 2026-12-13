package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.muhammadfadhil0.calories.data.ai.AiPlan
import com.muhammadfadhil0.calories.data.ai.AiPlanRepository
import com.muhammadfadhil0.calories.data.billing.CheckoutException
import com.muhammadfadhil0.calories.data.billing.ProCheckout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Buying Pro through Midtrans: opens the payment page, then checks for Pro when the user comes back. */
class ProPurchaseState internal constructor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repo: AiPlanRepository
) {
    var busy by mutableStateOf(false)
        private set

    /** Result or error to show under the button; null when there's nothing to say. */
    var message by mutableStateOf<String?>(null)
        private set

    internal var awaitingReturn = false

    fun start() {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                ProCheckout.start(context)
                awaitingReturn = true
            } catch (e: CheckoutException) {
                message = e.message
            } finally {
                busy = false
            }
        }
    }

    internal fun onReturn() {
        if (!awaitingReturn) return
        awaitingReturn = false
        busy = true
        message = context.getString(R.string.pro_checking_payment)
        scope.launch {
            val pro = ProCheckout.awaitPro(repo)
            busy = false
            // Buying Pro means using it; the server set profiles.ai_plan too.
            if (pro != null) repo.plan = AiPlan.PRO
            message = if (pro?.proUntil != null) {
                val until = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(pro.proUntil))
                context.getString(R.string.pro_payment_received, until)
            } else {
                context.getString(R.string.pro_payment_pending)
            }
        }
    }
}

@Composable
fun rememberProPurchase(): ProPurchaseState {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { ProPurchaseState(context, scope, AiPlanRepository(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) state.onReturn() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return state
}
