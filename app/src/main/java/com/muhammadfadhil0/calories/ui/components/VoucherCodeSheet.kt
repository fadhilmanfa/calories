package com.muhammadfadhil0.calories.ui.components

import com.muhammadfadhil0.calories.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.muhammadfadhil0.calories.data.ai.VoucherResult
import com.muhammadfadhil0.calories.ui.theme.CaloriesTheme
import kotlinx.coroutines.launch

/** Matches the vouchers.code check constraint on the server. */
const val VOUCHER_CODE_LENGTH = 7

/**
 * Voucher entry as 7 boxes, like an OTP field. Stays open on an error so the user can fix the code;
 * closes once the server accepts it and leaves the confirmation to [ProActivatedDialog].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoucherCodeSheet(
    onRedeem: suspend (String) -> VoucherResult,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Plain remember: the code shouldn't outlive the sheet in saved state.
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val submit: () -> Unit = {
        if (code.length == VOUCHER_CODE_LENGTH && !busy) {
            busy = true
            error = null
            scope.launch {
                val result = onRedeem(code)
                busy = false
                if (result.success) {
                    sheetState.hide()
                    ProActivation.confirmed = ProActivated(result.proUntil, result.extended)
                    onSuccess()
                } else {
                    error = result.message
                }
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        VoucherCodeContent(
            code = code,
            onCodeChange = { code = it; error = null },
            busy = busy,
            error = error,
            onSubmit = submit
        )
    }
}

@Composable
private fun VoucherCodeContent(
    code: String,
    onCodeChange: (String) -> Unit,
    busy: Boolean,
    error: String?,
    onSubmit: () -> Unit,
    autoFocus: Boolean = true
) {
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding() // keep the boxes and button above the keyboard
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = stringResource(R.string.ai_redeem_voucher),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        val codeDescription = stringResource(R.string.voucher_code_description, VOUCHER_CODE_LENGTH)
        // One hidden text field drives all boxes, so typing, deleting and pasting work like a normal field.
        BasicTextField(
            value = code,
            onValueChange = { typed ->
                // Pasted codes may come with spaces, dashes or lowercase letters.
                onCodeChange(typed.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(VOUCHER_CODE_LENGTH))
            },
            enabled = !busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus)
                .semantics { contentDescription = codeDescription },
            decorationBox = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(VOUCHER_CODE_LENGTH) { index ->
                        val current = index == code.length || (index == VOUCHER_CODE_LENGTH - 1 && code.length == VOUCHER_CODE_LENGTH)
                        val color = when {
                            error != null -> MaterialTheme.colorScheme.error
                            current -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outline
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(0.8f)
                                .border(if (current || error != null) 2.dp else 1.dp, color, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = code.getOrNull(index)?.toString().orEmpty(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        )
        Text(
            text = error ?: stringResource(R.string.voucher_hint, VOUCHER_CODE_LENGTH),
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center
        )
        Button(
            onClick = onSubmit,
            enabled = code.length == VOUCHER_CODE_LENGTH && !busy,
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape
        ) { Text(stringResource(if (busy) R.string.about_checking else R.string.voucher_redeem)) }
    }
}

@Preview(showBackground = true)
@Composable
private fun VoucherCodeSheetPreview() {
    CaloriesTheme(dynamicColor = false) {
        VoucherCodeContent(code = "7KQ2", onCodeChange = {}, busy = false, error = null, onSubmit = {}, autoFocus = false)
    }
}
