package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.tubuh.BMI_HEALTHY_MAX
import com.muhammadfadhil0.calories.data.tubuh.BMI_HEALTHY_MIN
import com.muhammadfadhil0.calories.data.tubuh.bmi
import com.muhammadfadhil0.calories.data.tubuh.healthyWeightRange
import com.muhammadfadhil0.calories.data.tubuh.isHealthyWeight
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * A "!" shown next to the target weight when it's outside the healthy range for [heightCm]; tapping it
 * explains why. Draws nothing when the target is healthy or a value is missing. A hint, not a rule.
 */
@Composable
fun HealthyWeightWarning(heightCm: Double?, targetKg: Double?) {
    if (heightCm == null || targetKg == null || isHealthyWeight(heightCm, targetKg)) return
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) HealthyWeightSheet(heightCm, targetKg, onDismiss = { open = false })
    IconButton(onClick = { open = true }) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = stringResource(R.string.healthy_title),
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HealthyWeightSheet(heightCm: Double, targetKg: Double, onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            HealthyWeightContent(heightCm, targetKg)
            Button(onClick = close, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text(stringResource(R.string.common_got_it)) }
        }
    }
}

@Composable
private fun HealthyWeightContent(heightCm: Double, targetKg: Double, modifier: Modifier = Modifier) {
    val range = healthyWeightRange(heightCm)
    val targetBmi = bmi(heightCm, targetKg)
    val under = targetBmi < BMI_HEALTHY_MIN
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            stringResource(R.string.healthy_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(24.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Line(stringResource(R.string.healthy_your_height), "${num(heightCm)} cm")
            Line(stringResource(R.string.healthy_weight), "${range.first}–${range.last} kg")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))
            Line(stringResource(R.string.healthy_your_target), "${num(targetKg)} kg", highlight = true)
            Line(
                stringResource(R.string.healthy_target_bmi),
                "${one(targetBmi)} · ${stringResource(if (under) R.string.healthy_underweight else if (targetBmi < 30) R.string.healthy_overweight else R.string.healthy_obese)}",
                highlight = true
            )
        }
        Text(
            stringResource(R.string.healthy_bmi_explained, one(BMI_HEALTHY_MIN), one(BMI_HEALTHY_MAX)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            stringResource(if (under) R.string.healthy_below else R.string.healthy_above),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            stringResource(R.string.healthy_bmi_caveat),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Line(label: String, value: String, highlight: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        )
    }
}


private fun one(value: Double) = String.format(Locale.US, "%.1f", value)

// 68.0 -> "68", 68.5 -> "68.5"
private fun num(value: Double) = if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

@Preview(showBackground = true)
@Composable
private fun HealthyWeightContentPreview() {
    CaloriesTheme(dynamicColor = false) { HealthyWeightContent(170.0, 50.0, Modifier.padding(24.dp)) }
}
