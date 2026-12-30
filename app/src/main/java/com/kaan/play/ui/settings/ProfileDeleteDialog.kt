package com.kaan.play.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.kaan.play.R
import com.kaan.play.data.sync.LocalProfileSummary
import com.kaan.play.ui.components.TextButton
import com.kaan.play.ui.tv.dpadLeavesTextField
import com.kaan.play.ui.tv.rememberInitialFocus

/** Birim testli kural: PIN'li profile giriş, düzenleme ve silme yalnızca doğru PIN ile olur. */
object ProfilePinRules {
    fun allows(profile: LocalProfileSummary, pin: String, verifyPin: (LocalProfileSummary, String) -> Boolean): Boolean =
        !profile.hasPin || (pin.isNotBlank() && verifyPin(profile, pin))
}

/** "Profil silinsin mi?" Silme tüm cihazlara yayıldığı için her zaman sorulur; başlangıç odağı Vazgeç'tedir. */
@Composable
fun ProfileDeleteDialog(
    profile: LocalProfileSummary,
    verifyPin: (LocalProfileSummary, String) -> Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pin by remember(profile.id) { mutableStateOf("") }
    var pinError by remember(profile.id) { mutableStateOf(false) }
    // Pencere açılırken sistem odağı kendiliğinden PIN alanına verebilir; bu sayılmaz, odak Vazgeç'e alınır. Kullanıcı alana
    // geçtiyse (dokunarak ya da Vazgeç'ten kumandayla) sonraki tuş odağı geri çekmesin.
    var cancelFocused by remember(profile.id) { mutableStateOf(false) }
    var pinEntered by remember(profile.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_delete_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.profile_delete_message, profile.name))
                if (profile.hasPin) {
                    val inputMode = LocalInputModeManager.current
                    OutlinedTextField(
                        value = pin,
                        onValueChange = {
                            if (it.length <= 4 && it.all { c -> c.isDigit() }) {
                                pin = it
                                pinError = false
                            }
                        },
                        label = { Text(stringResource(R.string.profile_delete_pin_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = pinError,
                        supportingText = {
                            if (pinError) Text(stringResource(R.string.profile_pin_prompt_error), color = MaterialTheme.colorScheme.error)
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged {
                                if (it.isFocused && (cancelFocused || inputMode.inputMode == InputMode.Touch)) pinEntered = true
                            }
                            .dpadLeavesTextField(),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (ProfilePinRules.allows(profile, pin, verifyPin)) onConfirm() else pinError = true
                },
            ) {
                Text(stringResource(R.string.profile_edit_delete_action), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            // Pencerenin kendi giriş kipi okunsun diye odak burada (pencerenin içinde) istenir.
            val cancelFocus = rememberInitialFocus(enabled = !pinEntered)
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.focusRequester(cancelFocus).onFocusChanged { if (it.isFocused) cancelFocused = true },
            ) {
                Text(stringResource(R.string.profile_delete_cancel))
            }
        },
    )
}
