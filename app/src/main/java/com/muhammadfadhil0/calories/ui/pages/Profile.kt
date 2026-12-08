package com.muhammadfadhil0.calories.ui.pages

import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

@Composable
fun Profile(modifier: Modifier = Modifier, bottomPadding: Dp = 0.dp) {
    // shortcut: profile values and switches are local state only; move to DataStore when settings are persisted.
    var reminders by rememberSaveable { mutableStateOf(true) }
    var darkMode by rememberSaveable { mutableStateOf(false) }
    var height by rememberSaveable { mutableStateOf("170") }
    var weight by rememberSaveable { mutableStateOf("68") }
    var targetWeight by rememberSaveable { mutableStateOf("63") }
    var dailyGoal by rememberSaveable { mutableStateOf("2000") } // same goal as Home
    var activity by rememberSaveable { mutableStateOf("Moderate") }
    // shortcut: API key is plain text in app-private SharedPreferences; use Android Keystore if the key guards paid usage.
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var apiKey by remember { mutableStateOf(prefs.getString("api_key", "").orEmpty()) }
    var provider by remember { mutableStateOf(prefs.getString("provider", "Claude").orEmpty()) }
    var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "").orEmpty()) }
    // Label of the row being edited; null means no sheet is open.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val closeSheet = { editing = null }

    when (editing) {
        "Height" -> NumberSheet("Height", height, "cm", { height = it }, closeSheet)
        "Weight" -> NumberSheet("Weight", weight, "kg", { weight = it }, closeSheet)
        "Target weight" -> NumberSheet("Target weight", targetWeight, "kg", { targetWeight = it }, closeSheet)
        "Daily goal" -> NumberSheet("Daily goal", dailyGoal, "kcal", { dailyGoal = it }, closeSheet)
        "Activity" -> ChoiceSheet("Activity", activity, listOf("Low", "Moderate", "High"), { activity = it }, closeSheet)
        "API key" -> TextSheet(
            title = "API key", value = apiKey, placeholder = "Paste your API key",
            hint = "Stored only on this device. Leave empty to remove.", secret = true,
            onSave = { apiKey = it; prefs.edit().putString("api_key", it).apply() }, onDismiss = closeSheet
        )
        "Provider" -> ChoiceSheet("Provider", provider, listOf("Claude", "OpenAI", "OpenRouter", "Custom"), {
            provider = it
            prefs.edit().putString("provider", it).apply()
        }, closeSheet)
        "Endpoint" -> TextSheet(
            title = "Endpoint", value = endpoint, placeholder = "https://api.example.com/v1",
            hint = "Must start with http:// or https://", secret = false,
            onSave = { endpoint = it; prefs.edit().putString("endpoint", it).apply() }, onDismiss = closeSheet,
            isValid = { it.isEmpty() || it.startsWith("https://") || it.startsWith("http://") }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // Bottom padding inside the scroll so the last card can scroll clear of the nav bar.
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = bottomPadding + 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(modifier = Modifier.size(72.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_person_filled),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        // TODO: replace sample profile with real data.
        Text(
            text = "Your name",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )

        Section("Body & goal") {
            InfoRow("Height", onClick = { editing = "Height" }) { EditableValue("$height cm") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Weight", onClick = { editing = "Weight" }) { EditableValue("$weight kg") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Target weight", onClick = { editing = "Target weight" }) { EditableValue("$targetWeight kg") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Daily goal", onClick = { editing = "Daily goal" }) { EditableValue("$dailyGoal kcal") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Activity", onClick = { editing = "Activity" }) { EditableValue(activity) }
        }

        Section("Settings") {
            // Only the last 4 characters are shown so the key isn't readable over the shoulder.
            InfoRow("API key", onClick = { editing = "API key" }) {
                EditableValue(if (apiKey.isEmpty()) "Not set" else "••••" + apiKey.takeLast(4))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Provider", onClick = { editing = "Provider" }) { EditableValue(provider) }
            // Only a custom provider needs its own endpoint.
            if (provider == "Custom") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                InfoRow("Endpoint", onClick = { editing = "Endpoint" }) {
                    EditableValue(
                        text = endpoint.ifEmpty { "Not set" },
                        modifier = Modifier.widthIn(max = 200.dp)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Units") { Value("Metric") }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Reminders") { Switch(checked = reminders, onCheckedChange = { reminders = it }) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("Dark mode") { Switch(checked = darkMode, onCheckedChange = { darkMode = it }) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("About") { Value("Version 1.0") }
        }
    }
}

// Same card look as the chart and meal cards in Home.
@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit) {
    Row(
        // Min height keeps text rows and switch rows the same size.
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClickLabel = "Edit", onClick = onClick) else Modifier)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        trailing()
    }
}

@Composable
private fun Value(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun EditableValue(text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Long values (endpoint URLs) shrink and end with "…" instead of pushing the pencil off.
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Icon(
            painter = painterResource(R.drawable.ic_edit),
            contentDescription = null, // the row's click label already says "Edit"
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

// Shared sheet frame; close() slides the sheet down before removing it.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val close: () -> Unit = { scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding() // keep the field and button above the keyboard
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            content(close)
        }
    }
}

// shortcut: whole numbers only; allow decimals if users need e.g. 68.5 kg.
@Composable
private fun NumberSheet(title: String, value: String, unit: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(value) }
    val valid = (text.toIntOrNull() ?: 0) > 0
    val focus = remember { FocusRequester() }

    EditSheet(title, onDismiss) { close ->
        // Inside the sheet's composition so the field is attached before focusing (opens the keyboard).
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.filter(Char::isDigit).take(5) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            singleLine = true,
            suffix = { Text(unit) },
            isError = !valid,
            supportingText = if (valid) null else { { Text("Enter a number above 0") } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        Button(
            onClick = { onSave(text); close() },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) { Text("Save") }
    }
}

@Composable
private fun TextSheet(
    title: String,
    value: String,
    placeholder: String,
    hint: String,
    secret: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    isValid: (String) -> Boolean = { true }
) {
    // Plain remember, not rememberSaveable, so a key never lands in the saved-state bundle.
    var text by remember { mutableStateOf(value) }
    val valid = isValid(text)
    val focus = remember { FocusRequester() }

    EditSheet(title, onDismiss) { close ->
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.trim() },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            singleLine = true,
            placeholder = { Text(placeholder) },
            supportingText = { Text(hint) },
            isError = !valid,
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (secret) KeyboardType.Password else KeyboardType.Uri,
                autoCorrectEnabled = false
            )
        )
        Button(
            onClick = { onSave(text); close() },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) { Text("Save") }
    }
}

@Composable
private fun ChoiceSheet(title: String, value: String, options: List<String>, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    EditSheet(title, onDismiss) { close ->
        Column(Modifier.selectableGroup()) {
            options.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = option == value, role = Role.RadioButton) { onSave(option); close() },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    RadioButton(selected = option == value, onClick = null)
                    Text(text = option, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ProfilePreview() {
    CaloriesTheme(dynamicColor = false) {
        Profile()
    }
}
