package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import com.muhammadfadhil0.calories.data.deleteEntry
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.FoodAnalysis
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.SAMPLE_ANALYSIS
import com.muhammadfadhil0.calories.data.loadPhoto
import com.muhammadfadhil0.calories.data.toAnalysis
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Details of a saved meal, laid out like the result shown right after a scan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealDetailSheet(entry: FoodEntry, onDismiss: () -> Unit, onEdit: () -> Unit) {
    val context = LocalContext.current
    val photo by produceState<ImageBitmap?>(null, entry.photoPath, entry.remotePhoto) {
        value = withContext(Dispatchers.IO) { loadPhoto(context, entry) }
    }
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.meal_delete_title)) },
        text = { Text(stringResource(R.string.meal_delete_body, entry.name)) },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch {
                    deleteEntry(context, entry)
                    onDismiss()
                }
            }) { Text(stringResource(R.string.common_delete), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) } }
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))
            MealDetailBody(
                photo, entry.mealType, entry.toAnalysis(),
                // Meals entered by hand have no photo: skip the frame instead of showing an empty box.
                hasPhoto = entry.photoPath.isNotEmpty() || entry.remotePhoto != null,
                onEdit = onEdit, onDelete = { confirmDelete = true })
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

/** Copy of the scan result layout (ScanBottomSheet), kept separate on purpose. [photo] is null while loading. */
@Composable
private fun MealDetailBody(
    photo: ImageBitmap?,
    mealType: String,
    analysis: FoodAnalysis,
    hasPhoto: Boolean = true,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    if (hasPhoto) Surface(
        modifier = Modifier.fillMaxWidth().height(200.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = analysis.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
    if (hasPhoto) Spacer(modifier = Modifier.height(16.dp))
    Text(analysis.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
    Text(
        text = "${analysis.kcal} kcal",
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.primary
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 5.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(R.string.meal_estimates_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Macro(stringResource(R.string.macro_protein), analysis.proteinG)
        Macro(stringResource(R.string.macro_carbs), analysis.carbsG)
        Macro(stringResource(R.string.macro_fat), analysis.fatG)
    }
    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(modifier = Modifier.height(12.dp))
    Text(stringResource(R.string.meal_breakdown), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    // Scans saved before the breakdown was stored have no items.
    if (analysis.items.isEmpty()) {
        Text(
            text = stringResource(R.string.meal_no_breakdown),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 6.dp)
        )
    }
    analysis.items.forEach { item ->
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${item.kcal} kcal",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(modifier = Modifier.weight(1f), onClick = onEdit, shape = CircleShape) {
            Text(stringResource(R.string.common_edit))
        }
        Button(
            modifier = Modifier.weight(1f),
            onClick = onDelete,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )
        ) {
            Text(stringResource(R.string.common_delete))
        }
    }
}

@Composable
private fun Macro(label: String, grams: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$grams g", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun MealDetailBodyPreview() {
    CaloriesTheme(dynamicColor = false) {
        Column(modifier = Modifier.padding(24.dp)) { MealDetailBody(null, "Lunch", SAMPLE_ANALYSIS, onEdit = {}, onDelete = {}) }
    }
}
