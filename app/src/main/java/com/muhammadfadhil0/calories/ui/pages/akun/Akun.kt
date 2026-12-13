package com.muhammadfadhil0.calories.ui.pages.akun

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import com.muhammadfadhil0.calories.ui.components.displayName
import com.muhammadfadhil0.calories.ui.components.sexLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.data.akun.AkunRepository
import com.muhammadfadhil0.calories.data.akun.SEXES
import com.muhammadfadhil0.calories.data.akun.AuthRepository
import com.muhammadfadhil0.calories.ui.components.EditableValue
import com.muhammadfadhil0.calories.ui.components.ChoiceSheet
import com.muhammadfadhil0.calories.ui.components.InfoRow
import com.muhammadfadhil0.calories.ui.components.LocalAuth
import com.muhammadfadhil0.calories.ui.components.Section
import com.muhammadfadhil0.calories.ui.components.SettingsSubPage
import com.muhammadfadhil0.calories.ui.components.TextSheet
import com.muhammadfadhil0.calories.ui.components.Value
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

@Composable
fun Akun(onBack: () -> Unit, modifier: Modifier = Modifier, topPadding: Dp = 0.dp, bottomPadding: Dp = 0.dp) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val repo = AkunRepository(context)
    val inPreview = LocalInspectionMode.current
    val email = remember { if (inPreview) "you@example.com" else AuthRepository.email.orEmpty() }
    val scope = rememberCoroutineScope()
    val auth = LocalAuth.current
    var name by remember { mutableStateOf(repo.name) }
    var editing by remember { mutableStateOf(false) }
    var sex by remember { mutableStateOf(repo.sex) }
    var editingSex by remember { mutableStateOf(false) }
    var confirmSignOut by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deleteText by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    if (confirmSignOut) AlertDialog(
        onDismissRequest = { confirmSignOut = false },
        title = { Text(stringResource(R.string.akun_sign_out_title)) },
        text = {
            Text(
                stringResource(R.string.akun_sign_out_body)
            )
        },
        confirmButton = {
            TextButton(onClick = {
                confirmSignOut = false
                scope.launch { AuthRepository.signOut(context) }
            }) { Text(stringResource(R.string.akun_sign_out)) }
        },
        dismissButton = { TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.common_cancel)) } }
    )

    if (confirmDelete) AlertDialog(
        onDismissRequest = { if (!deleting) confirmDelete = false },
        title = { Text(stringResource(R.string.akun_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.akun_delete_body))
                Text(stringResource(R.string.akun_delete_type))
                OutlinedTextField(
                    value = deleteText,
                    onValueChange = { deleteText = it },
                    singleLine = true,
                    enabled = !deleting,
                    placeholder = { Text("DELETE") },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                // Keyboards often auto-capitalize only the first letter or add a trailing space.
                enabled = deleteText.trim().equals("DELETE", ignoreCase = true) && !deleting,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                onClick = {
                    deleting = true
                    deleteError = null
                    scope.launch {
                        try {
                            AuthRepository.deleteAccount(context)
                            confirmDelete = false
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            deleteError = e.message ?: resources.getString(R.string.akun_delete_failed)
                        }
                        deleting = false
                    }
                }
            ) {
                if (deleting) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.akun_delete))
            }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }, enabled = !deleting) { Text(stringResource(R.string.common_cancel)) } }
    )

    if (editing) TextSheet(
        title = stringResource(R.string.login_name), value = name, placeholder = stringResource(R.string.akun_your_name), hint = stringResource(R.string.akun_name_hint), secret = false,
        onSave = { name = it.trim().ifEmpty { "Your name" }; repo.name = name },
        onDismiss = { editing = false },
        isValid = { it.isNotBlank() }
    )

    if (editingSex) ChoiceSheet(stringResource(R.string.body_sex), sex, SEXES, { sex = it; repo.sex = it }, { editingSex = false }, label = { sexLabel(it) })

    SettingsSubPage(stringResource(R.string.akun_title), onBack, modifier, topPadding, bottomPadding) {
        Section(stringResource(R.string.akun_profile)) {
            InfoRow(stringResource(R.string.login_name), onClick = { editing = true }) { EditableValue(displayName(name)) }
            if (auth.signedIn) InfoRow(stringResource(R.string.login_email)) { Value(email) }
            // Used by the AI calorie recommendation (Mifflin-St Jeor differs by sex).
            InfoRow(stringResource(R.string.body_sex), onClick = { editingSex = true }) { EditableValue(if (sex.isEmpty()) stringResource(R.string.common_not_set) else sexLabel(sex)) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (auth.signedIn) {
            TextButton(onClick = { confirmSignOut = true }) {
                Text(stringResource(R.string.akun_sign_out), color = MaterialTheme.colorScheme.error)
            }
            TextButton(onClick = { deleteText = ""; deleteError = null; confirmDelete = true }) {
                Text(stringResource(R.string.akun_delete), color = MaterialTheme.colorScheme.error)
            }
        } else {
            // Guest: everything stays on this phone until they sign in.
            Text(
                text = stringResource(R.string.akun_guest_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(onClick = auth.openLogin, shape = CircleShape) { Text(stringResource(R.string.login_sign_in)) }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AkunPreview() {
    CaloriesTheme(dynamicColor = false) { Akun(onBack = {}) }
}
