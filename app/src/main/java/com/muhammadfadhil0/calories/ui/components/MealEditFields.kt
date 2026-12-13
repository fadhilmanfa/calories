package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.Ingredient
import com.muhammadfadhil0.calories.data.MEAL_TYPES
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

/** One breakdown row while it is being edited; numbers stay text so a field can be empty mid-edit. */
data class ItemDraft(val name: String, val grams: String, val kcal: String) {
    val nameValid get() = name.isNotBlank()
    val kcalValue get() = kcal.toIntOrNull() ?: 0

    fun toIngredient() = Ingredient(name.trim(), grams.toIntOrNull() ?: 0, kcalValue)

    companion object {
        fun of(item: Ingredient) = ItemDraft(item.name, "${item.grams}", "${item.kcal}")
    }
}

/**
 * What the meal form holds while the user types. While the breakdown has items, the calories are their sum,
 * so the total and the breakdown can never disagree; with no items, [kcal] is typed by hand.
 */
data class MealDraft(
    val name: String,
    val kcal: String,
    val protein: String,
    val carbs: String,
    val fat: String,
    val mealType: String,
    val items: List<ItemDraft>
) {
    val kcalFromItems get() = items.isNotEmpty()
    val kcalValue get() = if (kcalFromItems) items.sumOf { it.kcalValue } else kcal.toIntOrNull() ?: 0

    val nameValid get() = name.isNotBlank()
    val kcalValid get() = kcalValue > 0
    val valid get() = nameValid && kcalValid && items.all { it.nameValid }

    val trimmedName get() = name.trim()
    // Empty macro fields count as 0 g.
    val proteinG get() = protein.toIntOrNull() ?: 0
    val carbsG get() = carbs.toIntOrNull() ?: 0
    val fatG get() = fat.toIntOrNull() ?: 0
    val ingredients get() = items.map { it.toIngredient() }

    companion object {
        fun of(name: String, kcal: Int, proteinG: Int, carbsG: Int, fatG: Int, mealType: String, items: List<Ingredient>) =
            MealDraft(name, "$kcal", "$proteinG", "$carbsG", "$fatG", mealType, items.map(ItemDraft::of))

        // Six fixed fields, then each item as name, grams, kcal.
        val Saver = listSaver<MealDraft, String>(
            save = {
                listOf(it.name, it.kcal, it.protein, it.carbs, it.fat, it.mealType) +
                    it.items.flatMap { item -> listOf(item.name, item.grams, item.kcal) }
            },
            restore = {
                MealDraft(
                    it[0], it[1], it[2], it[3], it[4], it[5],
                    it.drop(6).chunked(3).map { (name, grams, kcal) -> ItemDraft(name, grams, kcal) }
                )
            }
        )
    }
}

/** Name, calories, macros, meal type and breakdown of one meal; used by Edit meal and the scan result. */
@Composable
fun MealEditFields(
    draft: MealDraft,
    onChange: (MealDraft) -> Unit,
    modifier: Modifier = Modifier,
    // A new, empty form shouldn't open in red; Manual entry turns this on after the first save attempt.
    showErrors: Boolean = true
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { onChange(draft.copy(name = it.take(60))) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.login_name)) },
            singleLine = true,
            isError = showErrors && !draft.nameValid,
            supportingText = if (draft.nameValid || !showErrors) null else { { Text(stringResource(R.string.meal_enter_name)) } },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
        )

        NumberField(
            label = stringResource(R.string.meal_calories),
            value = if (draft.kcalFromItems) "${draft.kcalValue}" else draft.kcal,
            unit = "kcal",
            onValueChange = { onChange(draft.copy(kcal = it)) },
            enabled = !draft.kcalFromItems,
            error = if (draft.kcalValid || !showErrors) null else stringResource(R.string.edit_number_above_zero),
            hint = if (draft.kcalFromItems) stringResource(R.string.meal_kcal_from_items) else null,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(stringResource(R.string.macro_protein), draft.protein, "g", { onChange(draft.copy(protein = it)) }, Modifier.weight(1f))
            NumberField(stringResource(R.string.macro_carbs), draft.carbs, "g", { onChange(draft.copy(carbs = it)) }, Modifier.weight(1f))
            NumberField(stringResource(R.string.macro_fat), draft.fat, "g", { onChange(draft.copy(fat = it)) }, Modifier.weight(1f))
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.meal_type), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                MEAL_TYPES.forEachIndexed { i, type ->
                    SegmentedButton(
                        selected = draft.mealType == type,
                        onClick = { onChange(draft.copy(mealType = type)) },
                        shape = SegmentedButtonDefaults.itemShape(i, MEAL_TYPES.size),
                        // No checkmark: four labels don't fit with it ("Breakfast" gets cut); the fill marks the choice.
                        icon = {},
                        // Default 12dp side padding leaves too little room for "Breakfast" on a phone.
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        label = { Text(mealTypeLabel(type), maxLines = 1) }
                    )
                }
            }
        }

        BreakdownFields(draft, onChange)
    }
}

@Composable
private fun BreakdownFields(draft: MealDraft, onChange: (MealDraft) -> Unit) {
    fun setItem(index: Int, item: ItemDraft) =
        onChange(draft.copy(items = draft.items.toMutableList().also { it[index] = item }))

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.meal_breakdown), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        draft.items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = item.name,
                    onValueChange = { setItem(index, item.copy(name = it.take(40))) },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.meal_item)) },
                    singleLine = true,
                    isError = !item.nameValid,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                )
                IconButton(onClick = {
                    val rest = draft.items.filterIndexed { i, _ -> i != index }
                    // Removing the last item keeps the total it had, now typed by hand, instead of dropping to 0.
                    onChange(draft.copy(items = rest, kcal = if (rest.isEmpty()) "${draft.kcalValue}" else draft.kcal))
                }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.meal_remove_item, item.name.ifBlank { stringResource(R.string.meal_item_lower) }),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
            // End padding lines the number fields up with the name field, not the remove button.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(end = 48.dp)) {
                NumberField(stringResource(R.string.meal_item_weight), item.grams, "g", { setItem(index, item.copy(grams = it)) }, Modifier.weight(1f))
                NumberField(stringResource(R.string.meal_calories), item.kcal, "kcal", { setItem(index, item.copy(kcal = it)) }, Modifier.weight(1f))
            }
        }
        TextButton(onClick = { onChange(draft.copy(items = draft.items + ItemDraft("", "", ""))) }) {
            Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.meal_add_item))
        }
    }
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    unit: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    error: String? = null,
    hint: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(5)) },
        modifier = modifier,
        enabled = enabled,
        label = { Text(label) },
        singleLine = true,
        suffix = { Text(unit) },
        isError = error != null,
        supportingText = (error ?: hint)?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun MealEditFieldsPreview() {
    CaloriesTheme(dynamicColor = false) {
        var draft by rememberSaveable(stateSaver = MealDraft.Saver) {
            mutableStateOf(
                MealDraft.of(
                    "Fried rice with egg", 520, 18, 68, 19, "Lunch",
                    listOf(Ingredient("Rice", 200, 260), Ingredient("Fried egg", 50, 90))
                )
            )
        }
        MealEditFields(draft, { draft = it }, Modifier.padding(24.dp))
    }
}
