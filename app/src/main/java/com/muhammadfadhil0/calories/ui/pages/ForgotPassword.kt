package com.muhammadfadhil0.calories.ui.pages

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.data.akun.AuthRepository
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * Email → code. A correct code signs the user in with a recovery session, and MainActivity then
 * shows SetPassword for the new password.
 */
@Composable
fun ForgotPassword(modifier: Modifier = Modifier, initialEmail: String = "", onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf(initialEmail) }
    var codeSent by rememberSaveable { mutableStateOf(false) }
    var code by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    // Supabase lets one email ask for a new code only once a minute.
    var resendIn by rememberSaveable { mutableIntStateOf(0) }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val inPreview = LocalInspectionMode.current

    // System back steps back through the page instead of closing the app.
    BackHandler(enabled = !busy) {
        if (codeSent) { codeSent = false; message = null } else onBack()
    }

    LaunchedEffect(resendIn) {
        if (resendIn > 0) {
            delay(1_000)
            resendIn--
        }
    }

    fun run(action: suspend () -> Unit) {
        busy = true
        message = null
        scope.launch {
            try {
                action()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message = authErrorText(context, e)
            }
            busy = false
        }
    }

    fun sendCode() = run {
        AuthRepository.resetPassword(email)
        codeSent = true
        code = ""
        resendIn = RESEND_SECONDS
    }

    if (showHelp) NoCodeSheet(
        email = email.trim(),
        resendIn = resendIn,
        onResend = { showHelp = false; sendCode() },
        onChangeEmail = { showHelp = false; codeSent = false; message = null },
        onDismiss = { showHelp = false }
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(if (codeSent) R.string.forgot_enter_code_title else R.string.forgot_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = if (codeSent) stringResource(R.string.forgot_code_sent_to, email.trim())
            else stringResource(R.string.forgot_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!codeSent) {
            val emailValid = email.contains('@')
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text(stringResource(R.string.login_email)) },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )
            message?.let { ErrorText(it) }
            Button(
                onClick = { sendCode() },
                enabled = emailValid && !busy,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (busy && !inPreview) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.forgot_send_code))
            }
        } else {
            val codeValid = code.length in CODE_LENGTHS
            OutlinedTextField(
                value = code,
                onValueChange = { input -> code = input.filter(Char::isDigit).take(CODE_LENGTHS.last) },
                label = { Text(stringResource(R.string.forgot_verification_code)) },
                singleLine = true,
                enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )
            message?.let { ErrorText(it) }
            Button(
                onClick = { run { AuthRepository.verifyRecoveryCode(email, code, context) } },
                enabled = codeValid && !busy,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (busy && !inPreview) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.common_next))
            }
        }

        // Right under the main button, in the same style as the other secondary buttons.
        OutlinedButton(
            onClick = onBack,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(stringResource(R.string.back_to_sign_in))
        }
        if (codeSent) OutlinedButton(
            onClick = { showHelp = true },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(stringResource(R.string.forgot_no_code))
        }
    }
}

/** Why a code may not arrive, with the two ways forward: resend or fix the email. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoCodeSheet(
    email: String,
    resendIn: Int,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Let the sheet slide away before the page changes underneath it.
    fun closeThen(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        NoCodeBody(
            email = email,
            resendIn = resendIn,
            onResend = { closeThen(onResend) },
            onChangeEmail = { closeThen(onChangeEmail) }
        )
    }
}

@Composable
private fun NoCodeBody(email: String, resendIn: Int, onResend: () -> Unit, onChangeEmail: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.forgot_no_code),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        // Supabase never says whether an email has an account (stops email enumeration), so neither do we.
        Reason(stringResource(R.string.forgot_reason_not_registered), stringResource(R.string.forgot_reason_not_registered_detail, email))
        Reason(stringResource(R.string.forgot_reason_typo), stringResource(R.string.forgot_reason_typo_detail))
        Reason(stringResource(R.string.forgot_reason_spam), stringResource(R.string.forgot_reason_spam_detail))
        Reason(stringResource(R.string.forgot_reason_delay), stringResource(R.string.forgot_reason_delay_detail))
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = onResend,
            enabled = resendIn == 0,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(if (resendIn > 0) stringResource(R.string.forgot_resend_in, resendIn) else stringResource(R.string.forgot_resend))
        }
        OutlinedButton(
            onClick = onChangeEmail,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(stringResource(R.string.forgot_change_email))
        }
    }
}

@Composable
private fun Reason(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
}

private const val RESEND_SECONDS = 60

// Supabase's email OTP length is 6 by default and can be set up to 10 in the dashboard.
private val CODE_LENGTHS = 6..10

@Preview(showBackground = true)
@Composable
private fun ForgotPasswordPreview() {
    CaloriesTheme(dynamicColor = false) { ForgotPassword(initialEmail = "you@example.com", onBack = {}) }
}

@Preview(showBackground = true)
@Composable
private fun NoCodeSheetPreview() {
    CaloriesTheme(dynamicColor = false) {
        NoCodeBody(email = "you@example.com", resendIn = 42, onResend = {}, onChangeEmail = {})
    }
}
