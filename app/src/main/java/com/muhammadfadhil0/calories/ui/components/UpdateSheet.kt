package com.muhammadfadhil0.calories.ui.components

import androidx.compose.ui.res.stringResource
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.update.UpdateInfo
import com.muhammadfadhil0.calories.data.update.canInstallUpdates
import com.muhammadfadhil0.calories.data.update.downloadUpdate
import com.muhammadfadhil0.calories.data.update.launchInstaller
import com.muhammadfadhil0.calories.data.update.openInstallSettings
import com.muhammadfadhil0.calories.data.update.pendingUpdateStep
import com.muhammadfadhil0.calories.data.update.snoozeUpdate
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.io.File

private enum class UpdateStep { Available, Guide, Allowed, Downloading, Install, Failed }

private const val ALLOWED_PAUSE_MS = 1200L
private const val SWITCH_DEMO_MS = 1100L

/**
 * Offers [info], walks the user through Android's "Install unknown apps" switch if needed, then
 * downloads the APK and opens the system installer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSheet(info: UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var step by rememberSaveable {
        val saved = context.pendingUpdateStep?.let { name -> UpdateStep.entries.find { it.name == name } }
        mutableStateOf(saved ?: UpdateStep.Available)
    }
    var openedSettings by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var apk by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(step) {
        context.pendingUpdateStep = if (step == UpdateStep.Guide) step.name else null
        when (step) {
            UpdateStep.Allowed -> {
                delay(ALLOWED_PAUSE_MS)
                step = UpdateStep.Downloading
            }
            UpdateStep.Downloading -> {
                progress = 0f
                step = try {
                    val file = downloadUpdate(context, info) { progress = it }
                    apk = file
                    launchInstaller(context, file)
                    UpdateStep.Install
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    UpdateStep.Failed
                }
            }
            // A restored sheet has no file in memory any more; download it again.
            UpdateStep.Install -> if (apk == null) step = UpdateStep.Downloading
            else -> Unit
        }
    }
    // The user comes back from system settings with the switch possibly turned on.
    LifecycleResumeEffect(step) {
        if (step == UpdateStep.Guide && canInstallUpdates(context)) step = UpdateStep.Allowed
        onPauseOrDispose { }
    }

    val dismiss = {
        context.pendingUpdateStep = null
        if (!info.required) snoozeUpdate(context)
        onDismiss()
    }
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { !info.required || it != SheetValue.Hidden }
    )
    ModalBottomSheet(
        onDismissRequest = { if (!info.required) dismiss() },
        sheetState = sheetState,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = !info.required,
            shouldDismissOnClickOutside = !info.required
        )
    ) {
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "updateStep"
        ) { current ->
            when (current) {
                UpdateStep.Available -> AvailableContent(
                    info = info,
                    onUpdate = {
                        step = if (canInstallUpdates(context)) UpdateStep.Downloading else UpdateStep.Guide
                    },
                    onLater = dismiss
                )
                UpdateStep.Guide -> GuideContent(
                    openedSettings = openedSettings,
                    showLater = !info.required,
                    onOpenSettings = {
                        openedSettings = true
                        openInstallSettings(context)
                    },
                    onLater = dismiss
                )
                UpdateStep.Allowed -> AllowedContent()
                UpdateStep.Downloading -> DownloadingContent(
                    progress = progress,
                    sizeBytes = info.sizeBytes,
                    showCancel = !info.required,
                    onCancel = dismiss
                )
                UpdateStep.Install -> InstallContent(
                    info = info,
                    onInstall = { apk?.let { launchInstaller(context, it) } }
                )
                UpdateStep.Failed -> FailedContent(
                    showLater = !info.required,
                    onRetry = { step = UpdateStep.Downloading },
                    onLater = dismiss
                )
            }
        }
    }
}

@Composable
private fun SheetColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        content()
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun HeaderIcon(@DrawableRes icon: Int) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(64.dp)) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun Title(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun Body(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AvailableContent(info: UpdateInfo, onUpdate: () -> Unit, onLater: () -> Unit) {
    SheetColumn {
        HeaderIcon(R.drawable.ic_system_update)
        Spacer(modifier = Modifier.height(16.dp))
        Title(stringResource(R.string.about_update_available))
        Spacer(modifier = Modifier.height(4.dp))
        Body(stringResource(R.string.update_version, info.versionName))
        if (info.required) {
            Spacer(modifier = Modifier.height(8.dp))
            Body(stringResource(R.string.update_required))
        }
        if (info.notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(20.dp))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        stringResource(R.string.update_whats_new),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        info.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onUpdate, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
            Text(stringResource(R.string.update_update))
        }
        if (!info.required) {
            TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.update_later)) }
        }
    }
}

@Composable
private fun GuideContent(
    openedSettings: Boolean,
    showLater: Boolean,
    onOpenSettings: () -> Unit,
    onLater: () -> Unit
) {
    SheetColumn {
        Title(stringResource(R.string.update_allow_title))
        Spacer(modifier = Modifier.height(8.dp))
        Body(stringResource(R.string.update_allow_body))
        Spacer(modifier = Modifier.height(20.dp))
        SwitchDemo()
        Spacer(modifier = Modifier.height(20.dp))
        GuideStep(number = 1, text = stringResource(R.string.update_step_open))
        GuideStep(number = 2, text = stringResource(R.string.update_step_turn_on))
        GuideStep(number = 3, text = stringResource(R.string.update_step_back))
        Spacer(modifier = Modifier.height(12.dp))
        // Some ROMs (e.g. Xiaomi) put a countdown warning in front of the switch.
        Text(
            stringResource(R.string.update_security_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(if (openedSettings) R.string.update_open_settings_again else R.string.update_open_settings))
        }
        if (showLater) {
            TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.update_later)) }
        }
    }
}

/** A copy of the system settings screen, with the switch flipping on, so the user knows what to look for. */
@Composable
private fun SwitchDemo() {
    var checked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(SWITCH_DEMO_MS)
            checked = !checked
        }
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIcon()
                Spacer(modifier = Modifier.width(12.dp))
                Text("Calories", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.update_allow_from_source),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Switch(checked = checked, onCheckedChange = null)
            }
        }
    }
}

@Composable
private fun AppIcon() {
    val context = LocalContext.current
    // The launcher icon is adaptive, which painterResource can't draw; the package manager renders it.
    val bitmap = remember {
        runCatching {
            context.packageManager.getApplicationIcon(context.packageName).toBitmap().asImageBitmap()
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(40.dp).clip(CircleShape))
    } else {
        Box(modifier = Modifier.size(40.dp))
    }
}

@Composable
private fun GuideStep(number: Int, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(28.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "$number",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun AllowedContent() {
    SheetColumn {
        Spacer(modifier = Modifier.height(24.dp))
        HeaderIcon(R.drawable.ic_check)
        Spacer(modifier = Modifier.height(16.dp))
        Title(stringResource(R.string.update_permission_allowed))
        Spacer(modifier = Modifier.height(4.dp))
        Body(stringResource(R.string.update_can_install))
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun DownloadingContent(progress: Float, sizeBytes: Long, showCancel: Boolean, onCancel: () -> Unit) {
    SheetColumn {
        HeaderIcon(R.drawable.ic_system_update)
        Spacer(modifier = Modifier.height(16.dp))
        Title(stringResource(R.string.update_downloading))
        Spacer(modifier = Modifier.height(20.dp))
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        val totalMb = sizeBytes / 1_048_576f
        Body(stringResource(R.string.update_progress, (progress * 100).toInt(), progress * totalMb, totalMb))
        Spacer(modifier = Modifier.height(16.dp))
        if (showCancel) {
            TextButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.common_cancel)) }
        }
    }
}

@Composable
private fun InstallContent(info: UpdateInfo, onInstall: () -> Unit) {
    SheetColumn {
        HeaderIcon(R.drawable.ic_check)
        Spacer(modifier = Modifier.height(16.dp))
        Title(stringResource(R.string.update_ready))
        Spacer(modifier = Modifier.height(4.dp))
        Body(stringResource(R.string.update_ready_body, info.versionName))
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onInstall, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
            Text(stringResource(R.string.update_install))
        }
    }
}

@Composable
private fun FailedContent(showLater: Boolean, onRetry: () -> Unit, onLater: () -> Unit) {
    SheetColumn {
        HeaderIcon(R.drawable.ic_warning)
        Spacer(modifier = Modifier.height(16.dp))
        Title(stringResource(R.string.update_download_failed))
        Spacer(modifier = Modifier.height(4.dp))
        Body(stringResource(R.string.update_check_connection))
        Spacer(modifier = Modifier.height(24.dp))
        Button(onClick = onRetry, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
            Text(stringResource(R.string.common_try_again))
        }
        if (showLater) {
            TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.update_later)) }
        }
    }
}

private val previewInfo = UpdateInfo(
    versionCode = 2,
    versionName = "1.1",
    notes = "Faster meal scans and a new dark theme.",
    apkUrl = "",
    sha256 = "",
    sizeBytes = 48_000_000
)

@Preview(showBackground = true)
@Composable
private fun AvailableContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        AvailableContent(info = previewInfo, onUpdate = {}, onLater = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun GuideContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        GuideContent(openedSettings = false, showLater = true, onOpenSettings = {}, onLater = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun AllowedContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        AllowedContent()
    }
}

@Preview(showBackground = true)
@Composable
private fun DownloadingContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        DownloadingContent(progress = 0.42f, sizeBytes = previewInfo.sizeBytes, showCancel = true, onCancel = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun InstallContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        InstallContent(info = previewInfo, onInstall = {})
    }
}

@Preview(showBackground = true)
@Composable
private fun FailedContentPreview() {
    CaloriesTheme(dynamicColor = false) {
        FailedContent(showLater = true, onRetry = {}, onLater = {})
    }
}
