package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import java.text.DateFormat
import java.util.Date

class ProActivated(val proUntil: Long?, val extended: Boolean)

/**
 * Pending "Pro is on" confirmation. Lives outside the screens because redeeming on the Plan screen
 * switches straight to the app, which would take a screen-owned dialog with it.
 */
object ProActivation {
    var confirmed by mutableStateOf<ProActivated?>(null)
}

/** Shown once after a voucher turns Pro on or extends it. */
@Composable
fun ProActivatedDialog() {
    val confirmed = ProActivation.confirmed ?: return
    ProActivatedAlert(confirmed, onDismiss = { ProActivation.confirmed = null })
}

@Composable
private fun ProActivatedAlert(confirmed: ProActivated, onDismiss: () -> Unit) {
    val until = confirmed.proUntil?.let { DateFormat.getDateInstance(DateFormat.LONG).format(Date(it)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.ic_spark),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text(stringResource(if (confirmed.extended) R.string.pro_extended_title else R.string.pro_now_title)) },
        text = {
            Text(
                when {
                    until == null -> stringResource(R.string.pro_voucher_applied)
                    confirmed.extended -> stringResource(R.string.pro_voucher_extended_until, until)
                    else -> stringResource(R.string.pro_voucher_applied_until, until)
                }
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_got_it)) } }
    )
}

@Preview(showBackground = true)
@Composable
private fun ProActivatedDialogPreview() {
    CaloriesTheme(dynamicColor = false) {
        ProActivatedAlert(ProActivated(proUntil = 1_800_000_000_000, extended = false), onDismiss = {})
    }
}
