package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

private const val PREFS = "settings"
private const val KEY_HIDE_SCAN_TIPS = "hide_scan_tips"

fun shouldShowScanTips(context: Context): Boolean =
    !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_HIDE_SCAN_TIPS, false)

private fun hideScanTips(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_HIDE_SCAN_TIPS, true).apply()
}

/**
 * Shown before the scan sheet. [onContinue] opens the camera; [onDismiss] cancels the scan.
 * In the [tour] it says what to do, points at the button and can't be dismissed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanTipsSheet(context: Context, onContinue: () -> Unit, onDismiss: () -> Unit, tour: Boolean = false) {
    if (tour) {
        RequiredBottomSheet { closeThen -> ScanTipsContent(tour = true, onContinue = { closeThen(onContinue) }) }
        return
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        ScanTipsContent(onContinue = { dontShowAgain ->
            if (dontShowAgain) hideScanTips(context)
            onContinue()
        })
    }
}

@Composable
private fun ScanTipsContent(tour: Boolean = false, onContinue: (dontShowAgain: Boolean) -> Unit) {
    var dontShowAgain by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(R.string.scantips_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(if (tour) 8.dp else 20.dp))
        if (tour) TourTip(stringResource(R.string.tour_tips_hint))
        TipRow(
            modifier = Modifier.padding(vertical = 20.dp),
            icon = R.drawable.ic_photo_camera,
            title = stringResource(R.string.scantips_clear_title),
            description = stringResource(R.string.scantips_clear_body)
        )
        TipRow(
            modifier = Modifier.padding(vertical = 20.dp),
            icon = R.drawable.ic_restaurant,
            title = stringResource(R.string.scantips_portion_title),
            description = stringResource(R.string.scantips_portion_body)
        )
        TipRow(
            modifier = Modifier.padding(vertical = 20.dp),
            icon = R.drawable.ic_warning,
            title = stringResource(R.string.scantips_mistakes_title),
            description = stringResource(R.string.scantips_mistakes_body)
        )
        Spacer(modifier = Modifier.height(20.dp))
        // The tour always shows these tips, so there's nothing to hide next time.
        if (!tour) Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = dontShowAgain, role = Role.Checkbox, onValueChange = { dontShowAgain = it }),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = dontShowAgain, onCheckedChange = null)
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.scantips_dont_show),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = { onContinue(dontShowAgain) },
            modifier = Modifier.fillMaxWidth().tourPulse(tour),
            shape = CircleShape
        ) {
            Text(stringResource(R.string.common_got_it))
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun TipRow(@DrawableRes icon: Int, title: String, description: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ScanTipsContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        ScanTipsContent(onContinue = {})
    }
}
