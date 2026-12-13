package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.muhammadfadhil0.calories.data.ai.AiSettings
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.tween
import com.muhammadfadhil0.calories.data.Ingredient
import com.muhammadfadhil0.calories.data.tampilan.AppTour
import com.muhammadfadhil0.calories.data.sync.SyncWorker
import java.util.UUID
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview as CameraPreview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.muhammadfadhil0.calories.data.AppDatabase
import com.muhammadfadhil0.calories.data.FoodAnalysis
import com.muhammadfadhil0.calories.data.ai.AiException
import com.muhammadfadhil0.calories.data.PhotoProblem
import com.muhammadfadhil0.calories.data.PhotoRejectedException
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.SAMPLE_ANALYSIS
import com.muhammadfadhil0.calories.data.analyzeFood
import com.muhammadfadhil0.calories.data.saveMealPhoto
import com.muhammadfadhil0.calories.data.tubuh.MealSchedule
import com.muhammadfadhil0.calories.data.tubuh.mealTypeFor
import com.muhammadfadhil0.calories.data.toJson
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import androidx.compose.ui.res.painterResource
import com.muhammadfadhil0.calories.R

private sealed interface ScanState {
    data object Camera : ScanState
    data class Analyzing(val photo: Bitmap) : ScanState
    data class Result(val photo: Bitmap, val analysis: FoodAnalysis) : ScanState
    data class Error(val message: String) : ScanState
    /** The AI asked for a new photo; [tip] is its advice, empty if it gave none. */
    data class Rejected(val photo: Bitmap, val problem: PhotoProblem, val tip: String) : ScanState
}

/** What Save stores: the AI result with any edits the user made on the result step. */
private data class ScanToSave(val photo: Bitmap, val analysis: FoodAnalysis, val mealType: String)

// ML Kit base-model labels that mean "there is food in frame". Unknown names just never match.
private val FOOD_LABELS = setOf(
    "Food", "Fast food", "Dessert", "Bread", "Cake", "Cookie", "Pizza", "Fruit", "Vegetable", "Sushi", "Pasta", "Noodle"
)
private const val FOOD_FRAMES_NEEDED = 5 // consecutive hits, so a passing glimpse doesn't trigger a capture

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanBottomSheet(onDismiss: () -> Unit, demo: Boolean = false) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasPermission = it
    }
    LaunchedEffect(Unit) {
        // The practice scan uses a sample photo, so it never needs the camera.
        if (!demo && !hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    var state by remember { mutableStateOf<ScanState>(ScanState.Camera) }
    // Read once per sheet: the setting can't change while the sheet is open.
    val autoCapture = remember { AiSettings(context).autoCapture }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    if (demo && state == ScanState.Camera) LaunchedEffect(Unit) {
        // "Finds" the food in the sample photo, like auto-capture would.
        delay(DEMO_DETECT_MS)
        val photo = withContext(Dispatchers.IO) { BitmapFactory.decodeResource(resources, R.drawable.tour_meal) }
        state = ScanState.Analyzing(photo)
    }

    (state as? ScanState.Analyzing)?.let { analyzing ->
        LaunchedEffect(analyzing) {
            if (demo) {
                delay(DEMO_ANALYZE_MS)
                state = ScanState.Result(analyzing.photo, sampleAnalysis(resources))
                return@LaunchedEffect
            }
            state = try {
                ScanState.Result(analyzing.photo, analyzeFood(context, analyzing.photo))
            } catch (e: PhotoRejectedException) {
                ScanState.Rejected(analyzing.photo, e.problem, e.tip)
            } catch (e: AiException) {
                ScanState.Error(e.message.orEmpty())
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                ScanState.Error(resources.getString(R.string.scan_error_generic))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        ScanSheetContent(
            state = state,
            hasPermission = hasPermission,
            saving = saving,
            onRequestPermission = { launcher.launch(Manifest.permission.CAMERA) },
            onFoodDetected = { state = ScanState.Analyzing(it) },
            onRetake = { state = ScanState.Camera },
            autoCapture = autoCapture,
            demo = demo,
            onSave = { toSave ->
                saving = true
                scope.launch {
                    try {
                        saveScan(context, toSave, demo)
                        onDismiss()
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        saving = false
                        Toast.makeText(context, resources.getString(R.string.scan_save_failed), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

/** A [demo] meal stays on this phone (never queued for sync) and is removed when the tour ends. */
private suspend fun saveScan(context: Context, toSave: ScanToSave, demo: Boolean = false) {
    val (photo, analysis, mealType) = toSave
    val now = System.currentTimeMillis()
    val uuid = UUID.randomUUID().toString()
    val file = saveMealPhoto(context, photo, "$uuid.jpg")
    AppDatabase.get(context).foodDao().insert(
        FoodEntry(
            uuid = uuid,
            updatedAt = now,
            eatenAt = now,
            mealType = mealType,
            name = analysis.name,
            kcal = analysis.kcal,
            proteinG = analysis.proteinG,
            carbsG = analysis.carbsG,
            fatG = analysis.fatG,
            photoPath = file.path,
            itemsJson = analysis.items.toJson(),
            pendingSync = !demo
        )
    )
    if (demo) AppTour.rememberDemoMeal(context, uuid) else SyncWorker.request(context)
}

private const val DEMO_DETECT_MS = 1_200L
private const val DEMO_ANALYZE_MS = 1_600L

/** Made-up result for the sample photo in the practice scan. */
private fun sampleAnalysis(resources: Resources) = FoodAnalysis(
    name = resources.getString(R.string.tour_sample_name),
    kcal = 560,
    proteinG = 24,
    carbsG = 68,
    fatG = 20,
    items = listOf(
        Ingredient(resources.getString(R.string.tour_sample_rice), 250, 390),
        Ingredient(resources.getString(R.string.tour_sample_fish), 50, 70),
        Ingredient(resources.getString(R.string.tour_sample_egg), 30, 45),
        Ingredient(resources.getString(R.string.tour_sample_crackers), 12, 55)
    )
)

@Composable
private fun ScanSheetContent(
    state: ScanState,
    hasPermission: Boolean,
    saving: Boolean,
    onRequestPermission: () -> Unit,
    onFoodDetected: (Bitmap) -> Unit,
    onRetake: () -> Unit,
    onSave: (ScanToSave) -> Unit,
    autoCapture: Boolean = true,
    demo: Boolean = false
) {
    val scroll = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding() // keeps the edit fields above the keyboard
            .verticalScroll(scroll)
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        Text(
            text = stringResource(if (state is ScanState.Result) R.string.scan_your_meal else R.string.scan_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        when (state) {
            ScanState.Camera -> if (demo) DemoCameraStep() else CameraStep(hasPermission, autoCapture, onRequestPermission, onFoodDetected)
            is ScanState.Analyzing -> AnalyzingStep(state.photo)
            is ScanState.Result -> ResultStep(state, saving, onRetake, onSave, demo, scroll)
            is ScanState.Error -> ErrorStep(message = state.message, onRetry = onRetake)
            is ScanState.Rejected -> RejectedStep(state, onRetake)
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PhotoFrame(height: Int = 360, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(height.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        content = content
    )
}

@Composable
private fun CameraStep(
    hasPermission: Boolean,
    autoCapture: Boolean,
    onRequestPermission: () -> Unit,
    onFoodDetected: (Bitmap) -> Unit
) {
    val camera = remember { CameraHandle() }
    PhotoFrame {
        if (hasPermission) {
            CameraPreviewView(
                camera = camera,
                autoCapture = autoCapture,
                onFoodDetected = onFoodDetected,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = stringResource(R.string.scan_camera_needed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onRequestPermission) { Text(stringResource(R.string.scan_allow_camera)) }
            }
        }
    }
    if (hasPermission) {
        Spacer(modifier = Modifier.height(12.dp))
        if (!autoCapture) {
            Spacer(modifier = Modifier.height(16.dp))
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                ShutterButton(enabled = camera.streaming, onClick = { camera.capture()?.let(onFoodDetected) })
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(if (autoCapture) R.string.scan_hint_auto else R.string.scan_hint_manual),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Stands in for the camera in the practice scan: the sample photo, as if the camera were on it. */
@Composable
private fun DemoCameraStep() {
    PhotoFrame {
        Image(
            painter = painterResource(R.drawable.tour_meal),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
    Spacer(modifier = Modifier.height(24.dp))
    Text(
        text = stringResource(R.string.tour_detecting),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnalyzingStep(photo: Bitmap) {
    PhotoFrame {
        Box {
            Image(
                bitmap = photo.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            LoadingIndicator(modifier = Modifier.align(Alignment.Center).size(96.dp))
        }
    }
    Spacer(modifier = Modifier.height(12.dp))
    Text(
        text = stringResource(R.string.scan_analyzing),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ResultStep(
    result: ScanState.Result,
    saving: Boolean,
    onRetake: () -> Unit,
    onSave: (ScanToSave) -> Unit,
    demo: Boolean = false,
    scroll: ScrollState? = null
) {
    val analysis = result.analysis
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    // Suggested from the meal times in Body & goal; the user can change it while editing.
    val suggestedMealType = remember {
        val now = System.currentTimeMillis()
        if (inPreview) MealSchedule.DEFAULT.mealTypeAt(now) else mealTypeFor(context, now)
    }
    // Edits live only in this step: Save stores them directly, Retake throws them away.
    var editing by rememberSaveable { mutableStateOf(false) }
    // Practice scan: points at Edit first, then at Save once Edit was tapped.
    var editShown by rememberSaveable { mutableStateOf(false) }
    // Practice scan: Save sits below the edit form, so glide down to it once Edit was tapped.
    if (demo && editShown && scroll != null) LaunchedEffect(Unit) {
        delay(400) // lets the edit form lay out, so the bottom is where Save really is
        scroll.animateScrollTo(scroll.maxValue, tween(1_500, easing = FastOutSlowInEasing))
    }
    var draft by rememberSaveable(stateSaver = MealDraft.Saver) {
        mutableStateOf(
            MealDraft.of(
                analysis.name, analysis.kcal, analysis.proteinG, analysis.carbsG, analysis.fatG,
                suggestedMealType, analysis.items
            )
        )
    }

    PhotoFrame(height = 200) {
        Image(
            bitmap = result.photo.asImageBitmap(),
            contentDescription = analysis.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
    if (editing) {
        MealEditFields(draft, { draft = it })
    } else {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = mealTypeLabel(draft.mealType),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { editing = true; editShown = true },
                enabled = !saving,
                modifier = Modifier.tourPulse(demo && !editShown)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.common_edit))
            }
        }
        if (demo && !editShown) TourTip(stringResource(R.string.tour_edit_hint))
        Text(draft.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = "${draft.kcalValue} kcal",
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
            Macro(stringResource(R.string.macro_protein), draft.proteinG)
            Macro(stringResource(R.string.macro_carbs), draft.carbsG)
            Macro(stringResource(R.string.macro_fat), draft.fatG)
        }
    }
    // The edit form has its own breakdown fields.
    if (!editing && draft.items.isNotEmpty()) {
        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(12.dp))
        Text(stringResource(R.string.meal_breakdown), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
    if (!editing) draft.ingredients.forEach { item ->
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${item.grams} g · ${item.kcal} kcal",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
    if (demo && editShown) {
        TourTip(stringResource(R.string.tour_save_hint))
        Spacer(modifier = Modifier.height(12.dp))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // The practice scan has no camera to go back to.
        OutlinedButton(onClick = onRetake, enabled = !saving && !demo, modifier = Modifier.weight(1f), shape = CircleShape) {
            Text(stringResource(R.string.scan_retake))
        }
        Button(
            onClick = {
                val edited = analysis.copy(
                    name = draft.trimmedName,
                    kcal = draft.kcalValue,
                    proteinG = draft.proteinG,
                    carbsG = draft.carbsG,
                    fatG = draft.fatG,
                    items = draft.ingredients
                )
                onSave(ScanToSave(result.photo, edited, draft.mealType))
            },
            enabled = !saving && draft.valid && (!demo || editShown),
            modifier = Modifier.weight(1f).tourPulse(demo && editShown && !saving),
            shape = CircleShape
        ) {
            Text(stringResource(if (saving) R.string.common_saving else R.string.common_save))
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

/** The AI couldn't read the photo: show it, say why, and send the user back to the camera. */
@Composable
private fun RejectedStep(rejected: ScanState.Rejected, onRetake: () -> Unit) {
    val unclear = rejected.problem == PhotoProblem.Unclear
    PhotoFrame(height = 240) {
        Box {
            Image(
                bitmap = rejected.photo.asImageBitmap(),
                contentDescription = stringResource(R.string.scan_rejected_photo),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            // Dims the photo so the badge reads as "this one didn't work".
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.align(Alignment.Center).size(64.dp)
            ) {
                Icon(
                    painter = painterResource(if (unclear) R.drawable.ic_photo_camera else R.drawable.ic_restaurant),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(18.dp)
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = stringResource(if (unclear) R.string.scan_unclear_title else R.string.scan_not_food_title),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        // The AI's own tip is specific to this photo; the template covers models that leave it empty.
        text = rejected.tip.ifEmpty {
            stringResource(if (unclear) R.string.scan_unclear_body else R.string.scan_not_food_body)
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
    if (unclear) {
        Spacer(modifier = Modifier.height(16.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RetakeTip(stringResource(R.string.scan_tip_light))
                RetakeTip(stringResource(R.string.scan_tip_steady))
                RetakeTip(stringResource(R.string.scan_tip_uncovered))
            }
        }
    }
    Spacer(modifier = Modifier.height(20.dp))
    Button(onClick = onRetake, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
        Text(stringResource(R.string.scan_retake_photo))
    }
}

@Composable
private fun RetakeTip(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ErrorStep(message: String, onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onRetry, shape = CircleShape) { Text(stringResource(R.string.common_try_again)) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalGetImage::class)
@Composable
private fun CameraPreviewView(
    camera: CameraHandle,
    autoCapture: Boolean,
    onFoodDetected: (Bitmap) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Inside a bottom sheet dialog, LocalContext is a ContextThemeWrapper, not the activity.
    val lifecycleOwner = LocalLifecycleOwner.current
    val providerFuture = remember { ProcessCameraProvider.getInstance(context) }
    var streaming by remember { mutableStateOf(false) }
    val previewView = remember { PreviewView(context).also { camera.previewView = it } }
    val currentOnFoodDetected by rememberUpdatedState(onFoodDetected)

    val labeler = remember {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.7f).build())
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val imageAnalysis = remember {
        var hits = 0
        var captured = false
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .also { analysis ->
                analysis.setAnalyzer(analysisExecutor) { proxy ->
                    val image = proxy.image
                    if (image == null || captured) {
                        proxy.close()
                        return@setAnalyzer
                    }
                    // ML Kit listeners run on the main thread, which previewView.bitmap requires.
                    labeler.process(InputImage.fromMediaImage(image, proxy.imageInfo.rotationDegrees))
                        .addOnSuccessListener { labels ->
                            hits = if (labels.any { it.text in FOOD_LABELS }) hits + 1 else 0
                            if (!captured && hits >= FOOD_FRAMES_NEEDED) {
                                previewView.bitmap?.let {
                                    captured = true
                                    currentOnFoodDetected(it)
                                }
                            }
                        }
                        .addOnCompleteListener { proxy.close() }
                }
            }
    }

    // Release the camera when the sheet closes; it is bound to the activity lifecycle.
    DisposableEffect(Unit) {
        onDispose {
            previewView.previewStreamState.removeObservers(lifecycleOwner)
            if (providerFuture.isDone) runCatching { providerFuture.get().unbindAll() }
            imageAnalysis.clearAnalyzer()
            labeler.close()
            analysisExecutor.shutdown()
        }
    }

    // Let the sheet finish its slide-in animation before the camera starts.
    var delayDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(1000)
        delayDone = true
    }

    Box(modifier = modifier) {
        if (delayDone) AndroidView(modifier = Modifier.fillMaxSize(), factory = {
            previewView.also { view ->
                view.previewStreamState.observe(lifecycleOwner) {
                    streaming = it == PreviewView.StreamState.STREAMING
                    camera.streaming = streaming
                }
                providerFuture.addListener({
                    val preview = CameraPreview.Builder().build()
                        .also { it.setSurfaceProvider(view.surfaceProvider) }
                    providerFuture.get().apply {
                        unbindAll()
                        // Manual mode skips food detection, so ML Kit doesn't run on every frame for nothing.
                        if (autoCapture) bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
                        else bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                    }
                }, ContextCompat.getMainExecutor(context))
            }
        })
        if (!streaming) LoadingIndicator(modifier = Modifier.align(Alignment.Center).size(96.dp))
    }
}

/** Lets the shutter button below the frame grab the camera's current picture. */
private class CameraHandle {
    var previewView: PreviewView? = null
    var streaming by mutableStateOf(false)

    // The preview frame, same as auto-capture uses, so both modes send the AI the same kind of photo.
    fun capture(): Bitmap? = previewView?.bitmap
}

/** Camera-style shutter: a filled circle inside a ring. Disabled until the preview is streaming. */
@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ring = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val takePhoto = stringResource(R.string.photo_take)
    Box(
        modifier = modifier
            .size(72.dp)
            .border(4.dp, ring, CircleShape)
            .padding(8.dp)
            .clip(CircleShape)
            .background(ring)
            .clickable(enabled = enabled, onClickLabel = takePhoto, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = takePhoto }
    )
}

private fun previewPhoto() = Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888)

@Preview(showBackground = true)
@Composable
private fun ScanSheetContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        ScanSheetContent(ScanState.Camera, hasPermission = false, saving = false, {}, {}, {}, {})
    }
}

@Preview(showBackground = true)
@Composable
private fun ScanAnalyzingPreview() {
    CaloriesTheme(dynamicColor = false) {
        ScanSheetContent(ScanState.Analyzing(previewPhoto()), hasPermission = true, saving = false, {}, {}, {}, {})
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ScanResultPreview() {
    CaloriesTheme(dynamicColor = false) {
        ScanSheetContent(
            ScanState.Result(previewPhoto(), SAMPLE_ANALYSIS),
            hasPermission = true, saving = false, {}, {}, {}, {}
        )
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ScanRejectedPreview() {
    CaloriesTheme(dynamicColor = false) {
        ScanSheetContent(
            ScanState.Rejected(previewPhoto(), PhotoProblem.Unclear, "The photo is too dark. Turn on more light and hold the phone steady."),
            hasPermission = true, saving = false, {}, {}, {}, {}
        )
    }
}

@Preview(showBackground = true, heightDp = 700)
@Composable
private fun ScanManualCameraPreview() {
    CaloriesTheme(dynamicColor = false) {
        ScanSheetContent(ScanState.Camera, hasPermission = true, saving = false, {}, {}, {}, {}, autoCapture = false)
    }
}
