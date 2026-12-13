package com.muhammadfadhil0.calories.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.akun.GuestMigration
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme

sealed interface GuestUploadState {
    /** [progress] is null before the first step reports. */
    data class Uploading(val progress: GuestMigration.Progress?) : GuestUploadState
    data class Error(val message: String) : GuestUploadState
    data object Done : GuestUploadState
}

/** Shown right after a guest signs in, while their meals, weigh-ins and profile move into the account. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuestUploadSheet(state: GuestUploadState, onRetry: () -> Unit, onClose: () -> Unit) {
    val uploading by rememberUpdatedState(state is GuestUploadState.Uploading)
    // Can't be swiped away mid-upload; leaving would only hide it, and sync waits for the upload anyway.
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !uploading }
    )
    ModalBottomSheet(onDismissRequest = { if (!uploading) onClose() }, sheetState = sheetState) {
        GuestUploadContent(state, onRetry, onClose)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun GuestUploadContent(state: GuestUploadState, onRetry: () -> Unit, onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(
                when (state) {
                    is GuestUploadState.Uploading -> R.drawable.ic_cloud_upload
                    is GuestUploadState.Error -> R.drawable.ic_warning
                    GuestUploadState.Done -> R.drawable.ic_check_circle
                }
            ),
            contentDescription = null,
            tint = if (state is GuestUploadState.Error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(
                when (state) {
                    is GuestUploadState.Uploading -> R.string.guest_upload_title
                    is GuestUploadState.Error -> R.string.guest_upload_failed_title
                    GuestUploadState.Done -> R.string.guest_upload_done_title
                }
            ),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = when (state) {
                is GuestUploadState.Uploading -> stepText(state.progress)
                is GuestUploadState.Error -> stringResource(R.string.guest_upload_failed_body, state.message)
                GuestUploadState.Done -> stringResource(R.string.guest_upload_done_body)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        when (state) {
            is GuestUploadState.Uploading -> {
                val progress = state.progress
                if (progress == null || progress.total == 0 || progress.stage == GuestMigration.Stage.PROFILE) {
                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    LinearWavyProgressIndicator(
                        progress = { progress.done.toFloat() / progress.total },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.guest_upload_keep_open),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            is GuestUploadState.Error -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f), shape = CircleShape) {
                    Text(stringResource(R.string.guest_upload_later))
                }
                Button(onClick = onRetry, modifier = Modifier.weight(1f), shape = CircleShape) {
                    Text(stringResource(R.string.common_try_again))
                }
            }
            GuestUploadState.Done -> Button(onClick = onClose, modifier = Modifier.fillMaxWidth(), shape = CircleShape) {
                Text(stringResource(R.string.common_continue))
            }
        }
    }
}

@Composable
private fun stepText(progress: GuestMigration.Progress?): String = when (progress?.stage) {
    null, GuestMigration.Stage.PROFILE -> stringResource(R.string.guest_upload_profile)
    // Shown as the item being sent, so "1 of 12" appears while the first one uploads.
    GuestMigration.Stage.MEALS -> stringResource(R.string.guest_upload_meals, minOf(progress.done + 1, progress.total), progress.total)
    GuestMigration.Stage.WEIGHTS -> stringResource(R.string.guest_upload_weights, minOf(progress.done + 1, progress.total), progress.total)
}

@Preview(showBackground = true)
@Composable
private fun GuestUploadingPreview() {
    CaloriesTheme(dynamicColor = false) {
        GuestUploadContent(GuestUploadState.Uploading(GuestMigration.Progress(GuestMigration.Stage.MEALS, 3, 12)), {}, {})
    }
}

@Preview(showBackground = true)
@Composable
private fun GuestUploadErrorPreview() {
    CaloriesTheme(dynamicColor = false) {
        GuestUploadContent(GuestUploadState.Error("No internet connection"), {}, {})
    }
}

@Preview(showBackground = true)
@Composable
private fun GuestUploadDonePreview() {
    CaloriesTheme(dynamicColor = false) {
        GuestUploadContent(GuestUploadState.Done, {}, {})
    }
}
