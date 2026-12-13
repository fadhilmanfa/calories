package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import android.content.Context
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import android.text.format.DateFormat
import java.util.Calendar
import kotlinx.coroutines.launch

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
fun NumberSheet(title: String, value: String, unit: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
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
            supportingText = if (valid) null else { { Text(stringResource(R.string.edit_number_above_zero)) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        Button(
            onClick = { onSave(text); close() },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) { Text(stringResource(R.string.common_save)) }
    }
}

@Composable
fun TextSheet(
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
        ) { Text(stringResource(R.string.common_save)) }
    }
}

@Composable
fun ChoiceSheet(
    title: String,
    value: String,
    options: List<String>,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    // Stored values stay English; this turns one into the text shown.
    label: @Composable (String) -> String = { it }
) {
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
                    Text(text = label(option), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

/** [minutes] after midnight in the phone's 12/24-hour style, e.g. "07:30" or "7:30 AM". */
fun formatTimeOfDay(context: Context, minutes: Int): String {
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, minutes / 60)
        set(Calendar.MINUTE, minutes % 60)
    }
    return DateFormat.getTimeFormat(context).format(time.time)
}

/** Picks a start and end time; both are minutes after midnight. Start and end must differ. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeRangeSheet(title: String, start: Int, end: Int, onSave: (start: Int, end: Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val is24Hour = DateFormat.is24HourFormat(context)
    val startState = rememberTimePickerState(start / 60, start % 60, is24Hour)
    val endState = rememberTimePickerState(end / 60, end % 60, is24Hour)
    var editingEnd by rememberSaveable { mutableStateOf(false) }
    val startMinutes = startState.hour * 60 + startState.minute
    val endMinutes = endState.hour * 60 + endState.minute
    val valid = startMinutes != endMinutes

    EditSheet(title, onDismiss) { close ->
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !editingEnd,
                onClick = { editingEnd = false },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) { Text(stringResource(R.string.edit_time_from, formatTimeOfDay(context, startMinutes))) }
            SegmentedButton(
                selected = editingEnd,
                onClick = { editingEnd = true },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) { Text(stringResource(R.string.edit_time_until, formatTimeOfDay(context, endMinutes))) }
        }
        TimePicker(
            state = if (editingEnd) endState else startState,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        if (!valid) {
            Text(
                text = stringResource(R.string.edit_time_same),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        Button(
            onClick = { onSave(startMinutes, endMinutes); close() },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) { Text(stringResource(R.string.common_save)) }
    }
}

/** Like NumberSheet, but allows one decimal (68.5 kg). [hint] sits under the field, e.g. when to weigh. */
@Composable
fun DecimalSheet(
    title: String,
    value: String,
    unit: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    range: ClosedFloatingPointRange<Double> = 20.0..400.0,
    hint: String? = null
) {
    var text by rememberSaveable { mutableStateOf(value) }
    val number = text.replace(',', '.').toDoubleOrNull()
    val valid = number != null && number in range
    val focus = remember { FocusRequester() }

    EditSheet(title, onDismiss) { close ->
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value = text,
            onValueChange = { input ->
                // Digits and one separator, at most one decimal; a comma counts as the separator too.
                val cleaned = input.replace(',', '.').filter { it.isDigit() || it == '.' }
                val parts = cleaned.split('.')
                if (parts.size <= 2 && parts[0].length <= 3 && (parts.getOrNull(1)?.length ?: 0) <= 1) text = cleaned
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            singleLine = true,
            suffix = { Text(unit) },
            isError = text.isNotEmpty() && !valid,
            supportingText = when {
                text.isNotEmpty() && !valid -> { { Text(stringResource(R.string.edit_number_range, range.start.toInt(), range.endInclusive.toInt())) } }
                hint != null -> { { Text(hint) } }
                else -> null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )
        Button(
            onClick = { onSave(number!!.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() }); close() },
            enabled = valid,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) { Text(stringResource(R.string.common_save)) }
    }
}

/**
 * Birthday typed as numbers, DD/MM/YYYY (the slashes are added as you type). [value] and the saved
 * value are ISO dates ("1999-03-12"), empty when unknown.
 */
@Composable
fun BirthDateSheet(value: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val initial = runCatching { LocalDate.parse(value) }.getOrNull()
    // Only the 8 digits are kept; the slashes are drawn by DateSlashes.
    var digits by rememberSaveable { mutableStateOf(initial?.format(DateTimeFormatter.ofPattern("ddMMyyyy")) ?: "") }
    val date = parseBirthDigits(digits)
    val complete = digits.length == 8
    val focus = remember { FocusRequester() }

    EditSheet(stringResource(R.string.edit_birthday), onDismiss) { close ->
        LaunchedEffect(Unit) { focus.requestFocus() }
        OutlinedTextField(
            value = digits,
            onValueChange = { digits = it.filter(Char::isDigit).take(8) },
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
            singleLine = true,
            placeholder = { Text(stringResource(R.string.edit_birthday_format)) },
            isError = complete && date == null,
            supportingText = {
                Text(stringResource(if (complete && date == null) R.string.edit_birthday_invalid else R.string.edit_birthday_format))
            },
            visualTransformation = DateSlashes,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
        )
        Button(
            onClick = { date?.let { onSave(it.toString()) }; close() },
            enabled = date != null,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) { Text(stringResource(R.string.common_save)) }
    }
}

/** "12031999" → 12 March 1999; null if incomplete, not a real date, in the future or before 1900. */
private fun parseBirthDigits(digits: String, today: LocalDate = LocalDate.now()): LocalDate? {
    if (digits.length != 8) return null
    val date = runCatching {
        LocalDate.of(digits.substring(4).toInt(), digits.substring(2, 4).toInt(), digits.substring(0, 2).toInt())
    }.getOrNull() ?: return null
    return date.takeIf { it.year >= 1900 && !it.isAfter(today) }
}

/** Shows "12031999" as "12/03/1999"; a slash appears after the day and month digits. */
private object DateSlashes : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val out = buildString {
            raw.forEachIndexed { i, c ->
                append(c)
                if ((i == 1 || i == 3) && i < raw.lastIndex) append('/')
            }
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset + when {
                offset > 4 -> 2
                offset > 2 -> 1
                else -> 0
            }.coerceAtMost(out.length - offset).coerceAtLeast(0)

            override fun transformedToOriginal(offset: Int) = (offset - when {
                offset > 5 -> 2
                offset > 2 -> 1
                else -> 0
            }).coerceIn(0, raw.length)
        }
        return TransformedText(AnnotatedString(out), mapping)
    }
}

/** A single time of day; [minutes] after midnight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeSheet(title: String, minutes: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(minutes / 60, minutes % 60, DateFormat.is24HourFormat(context))
    EditSheet(title, onDismiss) { close ->
        TimePicker(state = state, modifier = Modifier.align(Alignment.CenterHorizontally))
        Button(
            onClick = { onSave(state.hour * 60 + state.minute); close() },
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) { Text(stringResource(R.string.common_save)) }
    }
}

/** "12 Mar 1999 · 27 years", or [empty] when there's no date. */
@Composable
fun formatBirthDate(iso: String, age: Int?, empty: String = stringResource(R.string.common_not_set)): String {
    val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return empty
    val text = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    return if (age != null) "$text · ${pluralStringResource(R.plurals.age_years, age, age)}" else text
}

@Preview(showBackground = true)
@Composable
private fun TimeRangeSheetPreview() {
    CaloriesTheme(dynamicColor = false) { TimeRangeSheet("Breakfast", 4 * 60, 11 * 60, { _, _ -> }, {}) }
}

@Preview(showBackground = true)
@Composable
private fun BirthDateSheetPreview() {
    CaloriesTheme(dynamicColor = false) { BirthDateSheet("1999-03-12", {}, {}) }
}
