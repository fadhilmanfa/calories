package com.muhammadfadhil0.calories.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.muhammadfadhil0.calories.data.FoodEntry
import com.muhammadfadhil0.calories.data.SAMPLE_ANALYSIS
import com.muhammadfadhil0.calories.data.analyzeFood
import com.muhammadfadhil0.calories.data.mealTypeFor
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

private sealed interface ScanState {
    data object Camera : ScanState
    data class Analyzing(val photo: Bitmap) : ScanState
    data class Result(val photo: Bitmap, val analysis: FoodAnalysis) : ScanState
    data object Error : ScanState
}

// ML Kit base-model labels that mean "there is food in frame". Unknown names just never match.
private val FOOD_LABELS = setOf(
    "Food", "Fast food", "Dessert", "Bread", "Cake", "Cookie", "Pizza", "Fruit", "Vegetable", "Sushi", "Pasta", "Noodle"
)
private const val FOOD_FRAMES_NEEDED = 5 // consecutive hits, so a passing glimpse doesn't trigger a capture

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanBottomSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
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
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    var state by remember { mutableStateOf<ScanState>(ScanState.Camera) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    (state as? ScanState.Analyzing)?.let { analyzing ->
        LaunchedEffect(analyzing) {
            state = try {
                ScanState.Result(analyzing.photo, analyzeFood(analyzing.photo))
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                ScanState.Error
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
            onSave = { result ->
                saving = true
                scope.launch {
                    try {
                        saveScan(context, result.photo, result.analysis)
                        onDismiss()
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        saving = false
                        Toast.makeText(context, "Couldn't save your meal", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

private suspend fun saveScan(context: Context, photo: Bitmap, analysis: FoodAnalysis) {
    val now = System.currentTimeMillis()
    val file = File(context.filesDir, "scans/$now.jpg")
    withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        file.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 85, it) }
    }
    AppDatabase.get(context).foodDao().insert(
        FoodEntry(
            eatenAt = now,
            mealType = mealTypeFor(now),
            name = analysis.name,
            kcal = analysis.kcal,
            proteinG = analysis.proteinG,
            carbsG = analysis.carbsG,
            fatG = analysis.fatG,
            photoPath = file.path
        )
    )
}

@Composable
private fun ScanSheetContent(
    state: ScanState,
    hasPermission: Boolean,
    saving: Boolean,
    onRequestPermission: () -> Unit,
    onFoodDetected: (Bitmap) -> Unit,
    onRetake: () -> Unit,
    onSave: (ScanState.Result) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp)
    ) {
        Text(
            text = if (state is ScanState.Result) "Your meal" else "Scan your meal",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(16.dp))
        when (state) {
            ScanState.Camera -> CameraStep(hasPermission, onRequestPermission, onFoodDetected)
            is ScanState.Analyzing -> AnalyzingStep(state.photo)
            is ScanState.Result -> ResultStep(state, saving, onRetake, onSave = { onSave(state) })
            ScanState.Error -> ErrorStep(onRetry = onRetake)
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
private fun CameraStep(hasPermission: Boolean, onRequestPermission: () -> Unit, onFoodDetected: (Bitmap) -> Unit) {
    PhotoFrame {
        if (hasPermission) {
            CameraPreviewView(onFoodDetected = onFoodDetected, modifier = Modifier.fillMaxSize())
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Camera access is needed to scan your meal",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = onRequestPermission) { Text("Allow camera") }
            }
        }
    }
    if (hasPermission) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Point the camera at your meal. It will be captured automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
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
        text = "Analyzing your meal…",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ResultStep(result: ScanState.Result, saving: Boolean, onRetake: () -> Unit, onSave: () -> Unit) {
    val analysis = result.analysis
    PhotoFrame(height = 200) {
        Image(
            bitmap = result.photo.asImageBitmap(),
            contentDescription = analysis.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
    Spacer(modifier = Modifier.height(16.dp))
    Text(
        text = mealTypeFor(System.currentTimeMillis()),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
    )
    Text(analysis.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
    Text(
        text = "${analysis.kcal} kcal",
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.primary
    )
    Spacer(modifier = Modifier.height(16.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Macro("Protein", analysis.proteinG)
        Macro("Carbs", analysis.carbsG)
        Macro("Fat", analysis.fatG)
    }
    Spacer(modifier = Modifier.height(16.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Spacer(modifier = Modifier.height(12.dp))
    Text("Breakdown", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    analysis.items.forEach { item ->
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
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onRetake, enabled = !saving, modifier = Modifier.weight(1f), shape = CircleShape) {
            Text("Retake")
        }
        Button(onClick = onSave, enabled = !saving, modifier = Modifier.weight(1f), shape = CircleShape) {
            Text(if (saving) "Saving…" else "Save")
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
private fun ErrorStep(onRetry: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "We couldn't analyze this meal.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onRetry, shape = CircleShape) { Text("Try again") }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalGetImage::class)
@Composable
private fun CameraPreviewView(onFoodDetected: (Bitmap) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Inside a bottom sheet dialog, LocalContext is a ContextThemeWrapper, not the activity.
    val lifecycleOwner = LocalLifecycleOwner.current
    val providerFuture = remember { ProcessCameraProvider.getInstance(context) }
    var streaming by remember { mutableStateOf(false) }
    val previewView = remember { PreviewView(context) }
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
                }
                providerFuture.addListener({
                    val preview = CameraPreview.Builder().build()
                        .also { it.setSurfaceProvider(view.surfaceProvider) }
                    providerFuture.get().apply {
                        unbindAll()
                        bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageAnalysis)
                    }
                }, ContextCompat.getMainExecutor(context))
            }
        })
        if (!streaming) LoadingIndicator(modifier = Modifier.align(Alignment.Center).size(96.dp))
    }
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
