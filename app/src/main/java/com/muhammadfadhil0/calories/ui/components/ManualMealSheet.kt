package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.EstimatedItem
import com.muhammadfadhil0.calories.data.MEAL_TYPES
import com.muhammadfadhil0.calories.data.MealEstimate
import com.muhammadfadhil0.calories.data.SAMPLE_ESTIMATE
import com.muhammadfadhil0.calories.data.addManualEntry
import com.muhammadfadhil0.calories.data.ai.AiException
import com.muhammadfadhil0.calories.data.estimateMeal
import com.muhammadfadhil0.calories.data.formatQuantity
import com.muhammadfadhil0.calories.data.tubuh.MealSchedule
import com.muhammadfadhil0.calories.data.tubuh.mealTypeFor
import com.muhammadfadhil0.calories.data.unitLabel
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private sealed interface ManualState {
    /** Typed in by hand: name, calories, macros. Works without an account. */
    data object Form : ManualState
    /** AI path: the user describes the meal in words. */
    data object Name : ManualState
    data object Estimating : ManualState
    data class Result(val estimate: MealEstimate) : ManualState
    data class Error(val message: String) : ManualState
}

private const val QTY_STEP = 0.5
private const val QTY_MAX = 20.0

/**
 * Add a meal without a photo. The user types it in, or describes it and lets AI fill in calories,
 * macros and a breakdown. AI needs an account: [onSignInForAi] opens sign-in (the caller closes
 * this sheet first and reopens it with [startWithAi] afterwards).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualMealSheet(onDismiss: () -> Unit, startWithAi: Boolean = false, onSignInForAi: () -> Unit = {}) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val aiReady = LocalAuth.current.aiReady
    var description by rememberSaveable { mutableStateOf("") }
    var state by remember { mutableStateOf(if (startWithAi && aiReady) ManualState.Name else ManualState.Form) }
    var saving by remember { mutableStateOf(false) }

    if (state == ManualState.Estimating) LaunchedEffect(description) {
        state = try {
            ManualState.Result(estimateMeal(context, description))
        } catch (e: AiException) {
            ManualState.Error(e.message.orEmpty())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            ManualState.Error(resources.getString(R.string.manual_error_generic))
        }
    }

    fun save(block: suspend () -> Unit) {
        saving = true
        scope.launch {
            try {
                block()
                onDismiss()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                saving = false
                Toast.makeText(context, resources.getString(R.string.scan_save_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        ManualSheetContent(
            state = state,
            description = description,
            onDescriptionChange = { description = it },
            onUseAi = { if (aiReady) state = ManualState.Name else onSignInForAi() },
            aiReady = aiReady,
            onSaveTyped = { draft ->
                save {
                    addManualEntry(
                        context, draft.trimmedName, draft.mealType, draft.kcalValue,
                        draft.proteinG, draft.carbsG, draft.fatG, draft.ingredients
                    )
                }
            },
            onEstimate = { if (description.isNotBlank()) state = ManualState.Estimating },
            onBackToForm = { state = ManualState.Form },
            onBack = { state = ManualState.Name },
            onChange = { state = ManualState.Result(it) },
            saving = saving,
            onSave = { name, mealType, estimate -> save { addManualEntry(context, name, mealType, estimate) } }
        )
    }
}

@Composable
private fun ManualSheetContent(
    state: ManualState,
    description: String,
    onDescriptionChange: (String) -> Unit,
    onUseAi: () -> Unit,
    aiReady: Boolean,
    onSaveTyped: (MealDraft) -> Unit,
    onEstimate: () -> Unit,
    onBackToForm: () -> Unit,
    onBack: () -> Unit,
    onChange: (MealEstimate) -> Unit,
    saving: Boolean,
    onSave: (name: String, mealType: String, MealEstimate) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(
                when (state) {
                    is ManualState.Result -> R.string.scan_your_meal
                    ManualState.Form -> R.string.manual_add_title
                    else -> R.string.manual_title
                }
            ),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        when (state) {
            ManualState.Form -> FormStep(aiReady, saving, onUseAi, onSaveTyped)
            ManualState.Name -> NameStep(description, onDescriptionChange, onEstimate, onBackToForm)
            ManualState.Estimating -> EstimatingStep()
            is ManualState.Result -> ResultStep(state.estimate, onChange, saving, onBack, onSave)
            is ManualState.Error -> ErrorStep(state.message, onBack)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun FormStep(aiReady: Boolean, saving: Boolean, onUseAi: () -> Unit, onSave: (MealDraft) -> Unit) {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    var draft by rememberSaveable(stateSaver = MealDraft.Saver) {
        val now = System.currentTimeMillis()
        val mealType = if (inPreview) MealSchedule.DEFAULT.mealTypeAt(now) else mealTypeFor(context, now)
        mutableStateOf(MealDraft("", "", "", "", "", mealType, emptyList()))
    }
    var triedSave by rememberSaveable { mutableStateOf(false) }

    AiCard(aiReady, enabled = !saving, onClick = onUseAi)
    Spacer(modifier = Modifier.height(20.dp))
    MealEditFields(draft = draft, onChange = { draft = it }, showErrors = triedSave)
    Spacer(modifier = Modifier.height(24.dp))
    Button(
        onClick = {
            triedSave = true
            if (draft.valid) onSave(draft)
        },
        enabled = !saving,
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape
    ) { Text(stringResource(if (saving) R.string.common_saving else R.string.common_save)) }
}

/** Offers the AI path above the typed form; for guests it says that AI needs an account. */
@Composable
private fun AiCard(aiReady: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.ic_spark),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.manual_ai_button),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = stringResource(if (aiReady) R.string.manual_ai_body else R.string.manual_ai_sign_in),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
            if (!aiReady) Icon(
                painter = painterResource(R.drawable.ic_lock),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun NameStep(description: String, onChange: (String) -> Unit, onEstimate: () -> Unit, onBack: () -> Unit) {
    val focus = remember { FocusRequester() }
    val inPreview = LocalInspectionMode.current
    LaunchedEffect(Unit) { if (!inPreview) focus.requestFocus() }
    OutlinedTextField(
        value = description,
        onValueChange = { onChange(it.take(200)) },
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        label = { Text(stringResource(R.string.manual_food_name)) },
        placeholder = { Text(stringResource(R.string.manual_food_placeholder)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onEstimate() })
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.manual_food_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f), shape = CircleShape) {
            Text(stringResource(R.string.manual_type_instead))
        }
        Button(
            onClick = onEstimate,
            enabled = description.isNotBlank(),
            modifier = Modifier.weight(1f),
            shape = CircleShape
        ) { Text(stringResource(R.string.manual_estimate)) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EstimatingStep() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LoadingIndicator(modifier = Modifier.size(96.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.manual_estimating),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ResultStep(
    estimate: MealEstimate,
    onChange: (MealEstimate) -> Unit,
    saving: Boolean,
    onBack: () -> Unit,
    onSave: (name: String, mealType: String, MealEstimate) -> Unit
) {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    var name by rememberSaveable { mutableStateOf(estimate.name) }
    var mealType by rememberSaveable {
        val now = System.currentTimeMillis()
        mutableStateOf(if (inPreview) MealSchedule.DEFAULT.mealTypeAt(now) else mealTypeFor(context, now))
    }

    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(60) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.login_name)) },
        singleLine = true,
        isError = name.isBlank(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = "${estimate.kcal} kcal",
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.primary
    )
    Row(
        modifier = Modifier.padding(top = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp)
        )
        Text(stringResource(R.string.meal_estimates_warning), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
    Spacer(modifier = Modifier.height(16.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Macro(stringResource(R.string.macro_protein), estimate.proteinG)
        Macro(stringResource(R.string.macro_carbs), estimate.carbsG)
        Macro(stringResource(R.string.macro_fat), estimate.fatG)
    }

    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(modifier = Modifier.height(12.dp))
    Text(stringResource(R.string.meal_breakdown), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    estimate.items.forEachIndexed { i, item ->
        ItemRow(item) { qty ->
            onChange(estimate.copy(items = estimate.items.toMutableList().also { it[i] = item.copy(quantity = qty) }))
        }
    }

    Spacer(modifier = Modifier.height(16.dp))
    Text(stringResource(R.string.meal_type), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(modifier = Modifier.height(8.dp))
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        MEAL_TYPES.forEachIndexed { i, type ->
            SegmentedButton(
                selected = mealType == type,
                onClick = { mealType = type },
                shape = SegmentedButtonDefaults.itemShape(i, MEAL_TYPES.size),
                // Same as MealEditFields: no checkmark and narrow padding so "Breakfast" fits.
                icon = {},
                contentPadding = PaddingValues(horizontal = 4.dp),
                label = { Text(mealTypeLabel(type), maxLines = 1) }
            )
        }
    }

    Spacer(modifier = Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onBack, enabled = !saving, modifier = Modifier.weight(1f), shape = CircleShape) {
            Text(stringResource(R.string.common_back))
        }
        Button(
            onClick = { onSave(name.trim(), mealType, estimate) },
            enabled = !saving && name.isNotBlank() && estimate.kcal > 0,
            modifier = Modifier.weight(1f),
            shape = CircleShape
        ) { Text(stringResource(if (saving) R.string.common_saving else R.string.common_save)) }
    }
}

@Composable
private fun ItemRow(item: EstimatedItem, onQuantity: (Double) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(
                text = "${item.grams} g · ${item.kcal} kcal",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        FilledTonalIconButton(
            onClick = { onQuantity(item.quantity - QTY_STEP) },
            enabled = item.quantity > QTY_STEP,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(painterResource(R.drawable.ic_remove), contentDescription = stringResource(R.string.manual_less, item.name), modifier = Modifier.size(18.dp))
        }
        Column(
            modifier = Modifier.widthIn(min = 64.dp).padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                formatQuantity(item.quantity),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                unitLabel(item.unit, item.quantity),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        FilledTonalIconButton(
            onClick = { onQuantity(item.quantity + QTY_STEP) },
            enabled = item.quantity < QTY_MAX,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.manual_more, item.name), modifier = Modifier.size(18.dp))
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

@Composable
private fun ErrorStep(message: String, onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onRetry, shape = CircleShape) { Text(stringResource(R.string.common_try_again)) }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ManualFormGuestPreview() {
    CaloriesTheme(dynamicColor = false) {
        ManualSheetContent(ManualState.Form, "", {}, {}, false, {}, {}, {}, {}, {}, false) { _, _, _ -> }
    }
}

@Preview(showBackground = true)
@Composable
private fun ManualNamePreview() {
    CaloriesTheme(dynamicColor = false) {
        ManualSheetContent(ManualState.Name, "Nasi goreng", {}, {}, true, {}, {}, {}, {}, {}, false) { _, _, _ -> }
    }
}

@Preview(showBackground = true)
@Composable
private fun ManualEstimatingPreview() {
    CaloriesTheme(dynamicColor = false) {
        ManualSheetContent(ManualState.Estimating, "Nasi goreng", {}, {}, true, {}, {}, {}, {}, {}, false) { _, _, _ -> }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ManualResultPreview() {
    CaloriesTheme(dynamicColor = false) {
        ManualSheetContent(ManualState.Result(SAMPLE_ESTIMATE), "", {}, {}, true, {}, {}, {}, {}, {}, false) { _, _, _ -> }
    }
}

@Preview(showBackground = true)
@Composable
private fun ManualErrorPreview() {
    CaloriesTheme(dynamicColor = false) {
        ManualSheetContent(ManualState.Error("Add your API key in Profile first."), "", {}, {}, true, {}, {}, {}, {}, {}, false) { _, _, _ -> }
    }
}
