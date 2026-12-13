package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import java.io.File

/**
 * The meal photo with a "Change photo" menu: take a new one with the camera app or pick one from the gallery.
 * [onPicked] gets the new photo's Uri; the caller decodes it and only saves it when the user saves.
 * [loading] shows the loader in the frame (photo still downloading or decoding).
 */
@Composable
fun MealPhotoPicker(photo: ImageBitmap?, loading: Boolean, onPicked: (Uri) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var menuOpen by remember { mutableStateOf(false) }
    // Saveable: the camera app may run long enough for this activity to be recreated.
    var captureUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val cameraDir = remember { File(context.cacheDir, "camera") }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(onPicked)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = captureUri ?: return@rememberLauncherForActivityResult
        val name = uri.lastPathSegment
        if (taken) {
            // Earlier captures are no longer used: only the newest one can still be saved.
            cameraDir.listFiles()?.filter { it.name != name }?.forEach { it.delete() }
            onPicked(uri)
        } else {
            name?.let { File(cameraDir, it).delete() }
        }
    }
    fun launchCamera() {
        cameraDir.mkdirs()
        val file = File(cameraDir, "capture-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        captureUri = uri
        camera.launch(uri)
    }
    // The app declares CAMERA (for scanning), so Android refuses the camera intent until it is granted.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera()
        else Toast.makeText(context, resources.getString(R.string.photo_allow_camera), Toast.LENGTH_SHORT).show()
    }

    Surface(
        modifier = modifier.fillMaxWidth().height(200.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Box {
            when {
                loading -> AppLoader(Modifier.align(Alignment.Center))
                photo != null -> Image(
                    bitmap = photo,
                    contentDescription = stringResource(R.string.photo_meal),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                else -> Icon(
                    painter = painterResource(R.drawable.ic_image),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center).size(48.dp)
                )
            }
            Box(modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                FilledTonalButton(onClick = { menuOpen = true }, enabled = !loading) {
                    Icon(
                        painter = painterResource(R.drawable.ic_photo_camera),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(if (photo != null) R.string.photo_change else R.string.photo_add))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.photo_take)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) launchCamera() else permission.launch(Manifest.permission.CAMERA)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.photo_gallery)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_image), contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MealPhotoPickerPreview() {
    CaloriesTheme(dynamicColor = false) {
        MealPhotoPicker(photo = null, loading = false, onPicked = {}, modifier = Modifier.padding(24.dp))
    }
}
