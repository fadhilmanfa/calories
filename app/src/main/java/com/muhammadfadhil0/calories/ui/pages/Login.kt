package com.muhammadfadhil0.calories.ui.pages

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
    val scope = rememberCoroutineScope()
    var creating by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var repeated by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    fun run(action: suspend () -> String?) {
        busy = true
        message = null
        scope.launch {
            message = try {
                action()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                authErrorText(e)
            }
            busy = false
        }
    }

    val formValid = email.contains('@') && password.length >= MIN_PASSWORD &&
        (!creating || (name.isNotBlank() && password == repeated))

    Box(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState())
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = if (creating) "Create your account" else "Welcome back",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Your meals and goals are saved to your account, so they're safe if you change phones.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (creating) OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth()
                )
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Password",
                    supportingText = if (creating) ({ Text("At least $MIN_PASSWORD characters") }) else null,
                    enabled = !busy,
                    imeAction = if (creating) ImeAction.Next else ImeAction.Done
                )
                if (creating) PasswordField(
                    value = repeated,
                    onValueChange = { repeated = it },
                    label = "Repeat password",
                    supportingText = when {
                        repeated.isEmpty() -> null
                        password == repeated -> ({ Text("Passwords match") })
                        else -> ({ Text("Passwords don't match") })
                    },
                    enabled = !busy
                )
                message?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = {
                        run {
                            if (creating) {
                                val ready = AuthRepository.signUp(email, password)
                                // Saved on this phone now; it syncs to the account once signed in.
                                AkunRepository(context).name = name
                                if (ready) null
                                else "Check your email to confirm your account, then sign in."
                            } else {
                                AuthRepository.signIn(email, password, context)
                                null
                            }
                        }
                    },
                    enabled = formValid && !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text(if (creating) "Create account" else "Sign in")
                }
                OutlinedButton(
                    onClick = { creating = !creating; message = null; repeated = "" },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(if (creating) "Already have an account? Sign in" else "New here? Create an account")
                }
                if (!creating) TextButton(
                    onClick = { onForgotPassword(email.trim()) },
                    enabled = !busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Forgot password?")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f))
                    Text(
                        text = "or",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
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
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Image(painterResource(R.drawable.ic_google), contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Continue with Google")
                }
            }
        }
    }
}

private const val MIN_PASSWORD = 6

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
            text = "Set a new password",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Your email is verified. Choose a new password for this account.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PasswordField(
            value = password,
            onValueChange = { password = it },
            label = "New password",
            enabled = !busy,
            imeAction = ImeAction.Next
        )
        PasswordField(
            value = repeated,
            onValueChange = { repeated = it },
            label = "Repeat password",
            supportingText = when {
                repeated.isEmpty() -> null
                password == repeated -> ({ Text("Passwords match") })
                else -> ({ Text("Passwords don't match") })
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
                        authErrorText(e)
                    }
                    busy = false
                }
            },
            enabled = valid && !busy,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text("Save password")
        }
        TextButton(
            onClick = onCancel,
            enabled = !busy,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        ) {
            Text("Back to sign in")
        }
    }
}

fun authErrorText(e: Exception): String {
    Log.w("Login", "Sign-in failed", e)
    return when (e) {
        is AuthRestException -> e.errorDescription
        // Also thrown when Google rejects the app's package name or SHA-1, so don't blame the account alone.
        is NoCredentialException ->
            "Google sign-in isn't available. Check that a Google account is on this phone and the app is registered in Google Cloud."
        // Usually the Google Cloud setup (package name, SHA-1 or test users), not the network.
        is GetCredentialException -> "Google sign-in failed: ${e.errorMessage ?: e.type}"
        is HttpRequestException, is IOException -> "Couldn't connect. Check your internet and try again."
        else -> e.message ?: "Something went wrong. Please try again."
    }
}

@Preview(showBackground = true)
@Composable
private fun LoginPreview() {
    CaloriesTheme(dynamicColor = false) { Login() }
}

@Preview(showBackground = true)
@Composable
private fun SetPasswordPreview() {
    CaloriesTheme(dynamicColor = false) { SetPassword(onDone = {}, onCancel = {}) }
}
