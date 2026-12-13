package com.muhammadfadhil0.calories.ui.pages

import androidx.compose.ui.res.stringResource
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material3.Surface
import androidx.compose.material3.IconButton
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalFocusManager
import com.muhammadfadhil0.calories.ui.components.languageLabel
import com.muhammadfadhil0.calories.ui.components.LanguageSheet
import com.muhammadfadhil0.calories.data.tampilan.appLanguage
import androidx.compose.material3.Icon
import android.content.Context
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import android.util.Log
import io.github.jan.supabase.exceptions.HttpRequestException
import java.io.IOException
import com.muhammadfadhil0.calories.R
import com.muhammadfadhil0.calories.data.akun.AkunRepository
import com.muhammadfadhil0.calories.data.akun.AuthRepository
import com.muhammadfadhil0.calories.ui.components.PasswordField
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import io.github.jan.supabase.auth.exception.AuthRestException
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** Shown instead of the app until someone is signed in; MainActivity swaps it out when the session arrives. */
@Composable
fun Login(modifier: Modifier = Modifier, onForgotPassword: (email: String) -> Unit = {}) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var creating by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var repeated by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    // The "check your email" note after sign-up is good news, so it must not look like an error.
    var messageIsError by rememberSaveable { mutableStateOf(true) }
    var pickingLanguage by rememberSaveable { mutableStateOf(false) }

    if (pickingLanguage) LanguageSheet(onDismiss = { pickingLanguage = false })

    // Hides the alert on its own; the sign-up note stays longer because it tells the user what to do next.
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        delay(if (messageIsError) ERROR_VISIBLE_MS else NOTICE_VISIBLE_MS)
        message = null
    }

    fun run(action: suspend () -> String?) {
        busy = true
        message = null
        focusManager.clearFocus()
        scope.launch {
            try {
                message = action()
                messageIsError = false
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message = authErrorText(context, e)
                messageIsError = true
            }
            busy = false
        }
    }

    val formValid = email.contains('@') && password.length >= MIN_PASSWORD &&
        (!creating || (name.isNotBlank() && password == repeated))
    val mismatch = creating && repeated.isNotEmpty() && password != repeated

    fun submit() {
        if (!formValid || busy) return
        run {
            if (creating) {
                val ready = AuthRepository.signUp(email.trim(), password)
                // Saved on this phone now; it syncs to the account once signed in.
                AkunRepository(context).name = name.trim()
                if (ready) null
                else resources.getString(R.string.login_confirm_email)
            } else {
                AuthRepository.signIn(email.trim(), password, context)
                null
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 48.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AppIcon()
                Spacer(Modifier.height(24.dp))
                AnimatedContent(targetState = creating, label = "loginHeader") { isCreating ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(if (isCreating) R.string.login_create_title else R.string.login_welcome_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(if (isCreating) R.string.login_create_subtitle else R.string.login_welcome_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Spacer(Modifier.height(32.dp))

                AnimatedVisibility(visible = message != null) {
                    // Keeps the last text while the card animates out after message is cleared.
                    var shown by remember { mutableStateOf("") }
                    message?.let { shown = it }
                    MessageCard(
                        text = shown,
                        isError = messageIsError,
                        onDismiss = { message = null },
                        modifier = Modifier.padding(bottom = 16.dp)
                    )
                }
                AnimatedVisibility(visible = creating) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.login_name)) },
                        leadingIcon = { FieldIcon(R.drawable.ic_person_outline) },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    )
                }
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(stringResource(R.string.login_email)) },
                    leadingIcon = { FieldIcon(R.drawable.ic_mail) },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = stringResource(R.string.login_password),
                    leadingIcon = { FieldIcon(R.drawable.ic_lock) },
                    supportingText = if (creating) ({ Text(stringResource(R.string.login_password_min, MIN_PASSWORD)) }) else null,
                    enabled = !busy,
                    imeAction = if (creating) ImeAction.Next else ImeAction.Done,
                    keyboardActions = KeyboardActions(onDone = { submit() })
                )
                AnimatedVisibility(visible = creating) {
                    PasswordField(
                        value = repeated,
                        onValueChange = { repeated = it },
                        label = stringResource(R.string.login_repeat_password),
                        leadingIcon = { FieldIcon(R.drawable.ic_lock) },
                        isError = mismatch,
                        supportingText = when {
                            repeated.isEmpty() -> null
                            mismatch -> ({ Text(stringResource(R.string.login_passwords_mismatch)) })
                            else -> ({ Text(stringResource(R.string.login_passwords_match)) })
                        },
                        enabled = !busy,
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                AnimatedVisibility(visible = !creating, modifier = Modifier.align(Alignment.End)) {
                    TextButton(onClick = { onForgotPassword(email.trim()) }, enabled = !busy) {
                        Text(stringResource(R.string.login_forgot_password))
                    }
                }


                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = ::submit,
                    enabled = formValid && !busy,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    if (busy) CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else Text(
                        stringResource(if (creating) R.string.login_create_account else R.string.login_sign_in),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 24.dp)
                ) {
                    HorizontalDivider(Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.login_or),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    HorizontalDivider(Modifier.weight(1f))
                }
                OutlinedButton(
                    onClick = {
                        run {
                            try {
                                AuthRepository.signInWithGoogle(context)
                                null
                            } catch (_: GetCredentialCancellationException) {
                                null
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Image(painterResource(R.drawable.ic_google), contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.login_google), style = MaterialTheme.typography.titleMedium)
                }

                Spacer(Modifier.height(24.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(if (creating) R.string.login_have_account else R.string.login_new_here),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(
                        onClick = { creating = !creating; message = null; repeated = "" },
                        enabled = !busy
                    ) {
                        Text(stringResource(if (creating) R.string.login_have_account_action else R.string.login_new_here_action))
                    }
                }
                Spacer(Modifier.height(8.dp))
                // Before signing in there is no Profile yet, so the language can be changed here too.
                TextButton(onClick = { pickingLanguage = true }, enabled = !busy) {
                    Icon(painterResource(R.drawable.ic_language), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(languageLabel(appLanguage(context).name))
                }
            }
        }
    }
}

/** Launcher icon is an adaptive-icon XML, so its two layers are drawn here instead of painterResource(mipmap). */
@Composable
private fun AppIcon() {
    Box(
        modifier = Modifier
            .size(80.dp)
            .shadow(elevation = 2.dp, shape = RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
    ) {
        Image(painterResource(R.drawable.ic_launcher_background), contentDescription = null, modifier = Modifier.fillMaxSize())
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun FieldIcon(@DrawableRes id: Int) {
    Icon(painterResource(id), contentDescription = null, modifier = Modifier.size(24.dp))
}

@Composable
private fun MessageCard(text: String, isError: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(if (isError) R.drawable.ic_warning else R.drawable.ic_mail),
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.common_close),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private const val MIN_PASSWORD = 6
private const val ERROR_VISIBLE_MS = 5_000L
private const val NOTICE_VISIBLE_MS = 10_000L

/** Shown after a reset code or link signs the user in, instead of dropping them straight on Home. */
@Composable
fun SetPassword(modifier: Modifier = Modifier, onDone: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by rememberSaveable { mutableStateOf("") }
    var repeated by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    val valid = password.length >= MIN_PASSWORD && password == repeated

    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(32.dp))
        Text(
            text = stringResource(R.string.set_password_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.set_password_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PasswordField(
            value = password,
            onValueChange = { password = it },
            label = stringResource(R.string.set_password_new),
            enabled = !busy,
            imeAction = ImeAction.Next
        )
        PasswordField(
            value = repeated,
            onValueChange = { repeated = it },
            label = stringResource(R.string.login_repeat_password),
            supportingText = when {
                repeated.isEmpty() -> null
                password == repeated -> ({ Text(stringResource(R.string.login_passwords_match)) })
                else -> ({ Text(stringResource(R.string.login_passwords_mismatch)) })
            },
            enabled = !busy
        )
        message?.let {
            Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        Button(
            onClick = {
                busy = true
                message = null
                scope.launch {
                    message = try {
                        AuthRepository.updatePassword(password, context)
                        onDone()
                        null
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        authErrorText(context, e)
                    }
                    busy = false
                }
            },
            enabled = valid && !busy,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.set_password_save))
        }
        TextButton(
            onClick = onCancel,
            enabled = !busy,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text(stringResource(R.string.back_to_sign_in))
        }
    }
}

fun authErrorText(context: Context, e: Exception): String {
    Log.w("Login", "Sign-in failed", e)
    return when (e) {
        is AuthRestException -> e.errorDescription
        // Also thrown when Google rejects the app's package name or SHA-1, so don't blame the account alone.
        is NoCredentialException ->
            context.getString(R.string.auth_error_google_unavailable)
        // Usually the Google Cloud setup (package name, SHA-1 or test users), not the network.
        is GetCredentialException -> context.getString(R.string.auth_error_google_failed, e.errorMessage ?: e.type)
        is HttpRequestException, is IOException -> context.getString(R.string.error_no_connection)
        else -> e.message ?: context.getString(R.string.error_generic)
    }
}

@Preview(showBackground = true)
@Composable
private fun LoginPreview() {
    CaloriesTheme(dynamicColor = false) { Login() }
}

@Preview(showBackground = true, locale = "in")
@Composable
private fun LoginIndonesianPreview() {
    CaloriesTheme(dynamicColor = false) { Login() }
}

@Preview(showBackground = true)
@Composable
private fun SetPasswordPreview() {
    CaloriesTheme(dynamicColor = false) { SetPassword(onDone = {}, onCancel = {}) }
}
