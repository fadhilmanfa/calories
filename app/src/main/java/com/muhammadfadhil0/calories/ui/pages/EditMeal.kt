package com.muhammadfadhil0.calories.ui.pages

import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.decodeMealPhoto
import com.muhammadfadhil0.calories.data.entryById
import com.muhammadfadhil0.calories.data.loadPhoto
import com.muhammadfadhil0.calories.data.toAnalysis
import com.muhammadfadhil0.calories.data.toJson
import com.muhammadfadhil0.calories.data.updateEntry
import com.muhammadfadhil0.calories.ui.components.LoadingFade
import com.muhammadfadhil0.calories.ui.components.MealDraft
import com.muhammadfadhil0.calories.ui.components.MealEditFields
import com.muhammadfadhil0.calories.ui.components.MealPhotoPicker
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Loading state for the entry: still reading, found, or gone (deleted elsewhere).
private sealed interface Load {
    data object Loading : Load
    data class Found(val entry: FoodEntry) : Load
    data object Missing : Load
}

/** Corrects what the AI saved for one meal: photo, name, calories, macros, meal type and breakdown. */
@Composable
fun EditMeal(entryId: Long, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val load by produceState<Load>(Load.Loading, entryId) {
        // The form is heavy to compose. Built in the page's first frame, it held that frame for about a second on
        // slower phones, so the page appeared late. Wait for the slide-in to finish (reading the meal meanwhile)
        // and show the header and loader until then.
        value = coroutineScope {
            val entry = async { entryById(context, entryId) }
            delay(PAGE_ENTER_MS)
            entry.await()?.let { Load.Found(it) } ?: Load.Missing
        }
    }
    LaunchedEffect(load) { if (load == Load.Missing) onBack() }

    Column(modifier = modifier.fillMaxSize()) {
        EditMealHeader(onBack)
        LoadingFade(loaded = load is Load.Found, modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (val state = load) {
                is Load.Found -> EditMealForm(
                    entry = state.entry,
                    onSave = { edited, newPhoto -> scope.launch { updateEntry(context, edited, newPhoto); onBack() } }
                )
                else -> Spacer(Modifier.fillMaxSize())
            }
        }
    }
}

// Matches the page transition in MainActivity (slideInVertically, 300 ms).
private const val PAGE_ENTER_MS = 300L

@Composable
private fun EditMealHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.common_back),
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.meal_edit_title),
            modifier = Modifier.padding(start = 10.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EditMealForm(entry: FoodEntry, onSave: (FoodEntry, newPhoto: Bitmap?) -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val inPreview = LocalInspectionMode.current
    var saving by remember { mutableStateOf(false) }

    // The saved photo; may download first if this phone hasn't shown it yet.
    var savedPhotoLoaded by remember { mutableStateOf(inPreview) }
    val savedPhoto by produceState<ImageBitmap?>(null, entry.id) {
        if (inPreview) return@produceState
        value = withContext(Dispatchers.IO) { loadPhoto(context, entry) }
        savedPhotoLoaded = true
    }
    // A replacement picked from the camera or gallery; only written to disk when the user saves.
    var pickedUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val newPhoto by produceState<Bitmap?>(null, pickedUri) {
        value = null
        val uri = pickedUri ?: return@produceState
        value = decodeMealPhoto(context, uri)
        if (value == null) {
            Toast.makeText(context, resources.getString(R.string.meal_photo_open_failed), Toast.LENGTH_SHORT).show()
            pickedUri = null
        }
    }
    val newPhotoImage = remember(newPhoto) { newPhoto?.asImageBitmap() }
    val decoding = pickedUri != null && newPhoto == null
    val hasSavedPhoto = entry.photoPath.isNotEmpty() || entry.remotePhoto != null

    var draft by rememberSaveable(stateSaver = MealDraft.Saver) {
        mutableStateOf(
            MealDraft.of(
                entry.name, entry.kcal, entry.proteinG, entry.carbsG, entry.fatG, entry.mealType, entry.toAnalysis().items
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        MealPhotoPicker(
            photo = newPhotoImage ?: savedPhoto,
            loading = decoding || (pickedUri == null && hasSavedPhoto && !savedPhotoLoaded),
            onPicked = { pickedUri = it }
        )

        MealEditFields(draft, { draft = it })

        Spacer(Modifier.height(8.dp))

        Button(
            onClick = {
                saving = true
                onSave(
                    entry.copy(
                        name = draft.trimmedName,
                        kcal = draft.kcalValue,
                        proteinG = draft.proteinG,
                        carbsG = draft.carbsG,
                        fatG = draft.fatG,
                        mealType = draft.mealType,
                        itemsJson = draft.ingredients.toJson()
                    ),
                    newPhoto
                )
            },
            enabled = draft.valid && !decoding && !saving,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) {
            Text(stringResource(if (saving) R.string.common_saving else R.string.common_save))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun EditMealPreview() {
    CaloriesTheme(dynamicColor = false) {
        EditMealForm(
            entry = FoodEntry(1, 0L, "Lunch", "Fried rice with egg", 520, 18, 68, 19, ""),
            onSave = { _, _ -> }
        )
    }
}
