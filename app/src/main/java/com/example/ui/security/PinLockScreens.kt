package com.example.ui.security

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.security.PinManager
import com.example.security.VaultHealthState
import com.example.ui.components.LedgerCard
import com.example.ui.components.NumericKeypad
import com.example.ui.theme.MoneyHeroStyle
import com.example.ui.theme.MoneyTitleStyle
import kotlin.math.roundToInt

@Composable
fun SecurityGateScreen(
    state: SecurityUiState,
    biometricAvailable: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmitPin: () -> Unit,
    onToggleRecoverySaved: (Boolean) -> Unit,
    onCompleteRecoveryStep: () -> Unit,
    onTriggerBiometric: () -> Unit,
    onOpenRecoveryInput: () -> Unit,
    onCloseRecoveryInput: () -> Unit,
    onRecoveryInputChanged: (String) -> Unit,
    onVerifyRecoveryCode: () -> Unit,
    onCancelChangePin: () -> Unit,
    onContinueDespiteVaultError: () -> Unit = {}
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                state.vaultHealth is VaultHealthState.Degraded && state.stage != SecurityStage.UNLOCKED -> {
                    VaultUnavailableCard(
                        reason = state.vaultHealth.reason,
                        onContinueReadOnly = onContinueDespiteVaultError
                    )
                }

                state.stage == SecurityStage.SETUP_CREATE_PIN ||
                    state.stage == SecurityStage.SETUP_CONFIRM_PIN ||
                    state.stage == SecurityStage.LOCKED -> {
                    PinEntryLayout(
                        state = state,
                        biometricAvailable = biometricAvailable,
                        onDigit = onDigit,
                        onBackspace = onBackspace,
                        onSubmitPin = onSubmitPin,
                        onTriggerBiometric = onTriggerBiometric,
                        onOpenRecoveryInput = onOpenRecoveryInput,
                        onCancelChangePin = onCancelChangePin
                    )
                }

                state.stage == SecurityStage.SETUP_SHOW_RECOVERY -> {
                    RecoveryDisplayLayout(
                        recoveryCode = state.generatedRecoveryCode,
                        confirmed = state.recoverySavedConfirmed,
                        onToggleConfirmed = onToggleRecoverySaved,
                        onContinue = onCompleteRecoveryStep
                    )
                }

                state.stage == SecurityStage.RECOVERY_INPUT -> {
                    RecoveryVerifyLayout(
                        input = state.recoveryInputText,
                        errorMessage = state.errorMessage,
                        lockoutSeconds = state.recoveryLockoutRemainingSeconds,
                        isBusy = state.isBusy,
                        onInputChange = onRecoveryInputChanged,
                        onVerify = onVerifyRecoveryCode,
                        onBack = onCloseRecoveryInput
                    )
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun VaultUnavailableCard(
    reason: String,
    onContinueReadOnly: () -> Unit
) {
    LedgerCard(
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .testTag("vault_degraded_card"),
        containerColor = MaterialTheme.colorScheme.errorContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Secure storage warning",
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Secure Credential Storage Unavailable",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Android Keystore could not open the encrypted PIN vault. RupeeLedger will not fall back to unencrypted storage or silently erase your vault.\n\nReason: $reason",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onContinueReadOnly,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("vault_continue_button")
            ) {
                Text("Open App With Warning")
            }
        }
    }
}

@Composable
private fun PinEntryLayout(
    state: SecurityUiState,
    biometricAvailable: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmitPin: () -> Unit,
    onTriggerBiometric: () -> Unit,
    onOpenRecoveryInput: () -> Unit,
    onCancelChangePin: () -> Unit
) {
    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(state.errorNonce) {
        if (state.errorNonce > 0) {
            listOf(-18f, 18f, -12f, 12f, -6f, 0f).forEach { target ->
                shakeOffset.animateTo(target, animationSpec = tween(45))
            }
        }
    }

    val isSetup = state.stage == SecurityStage.SETUP_CREATE_PIN ||
        state.stage == SecurityStage.SETUP_CONFIRM_PIN
    val title = when (state.stage) {
        SecurityStage.SETUP_CREATE_PIN ->
            if (state.isChangePinFlow) "Enter New PIN" else "Create Your PIN"
        SecurityStage.SETUP_CONFIRM_PIN -> "Confirm Your PIN"
        else -> "Unlock RupeeLedger"
    }
    val subtitle = when (state.stage) {
        SecurityStage.SETUP_CREATE_PIN -> "Choose a 4 to 6 digit PIN for casual in-app access protection (salted hash)."
        SecurityStage.SETUP_CONFIRM_PIN -> "Re-enter your PIN to confirm."
        else -> "Enter your ${state.expectedPinLength}-digit PIN to continue."
    }

    Column(
        modifier = Modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isSetup) Icons.Rounded.Shield else Icons.Rounded.Lock,
                contentDescription = "App Lock",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(32.dp)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }

        val dotCount = if (isSetup) PinManager.MAX_PIN_LENGTH else state.expectedPinLength
        Row(
            modifier = Modifier
                .offset { IntOffset(shakeOffset.value.roundToInt(), 0) }
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(dotCount) { index ->
                val filled = index < state.enteredPin.length
                val requiredSlot = !isSetup || index < PinManager.MIN_PIN_LENGTH
                Box(
                    modifier = Modifier
                        .size(if (filled) 16.dp else 14.dp)
                        .clip(CircleShape)
                        .background(
                            if (filled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .border(
                            width = if (requiredSlot && !filled) 1.5.dp else 0.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                            shape = CircleShape
                        )
                )
            }
        }

        if (state.errorMessage != null) {
            Text(
                text = state.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("pin_error_text")
            )
        }

        NumericKeypad(
            onDigit = onDigit,
            onBackspace = onBackspace,
            enabled = state.lockoutRemainingSeconds == 0,
            testTagPrefix = "pin_key"
        )

        if (isSetup) {
            Button(
                onClick = onSubmitPin,
                enabled = !state.isBusy && state.enteredPin.length in PinManager.MIN_PIN_LENGTH..PinManager.MAX_PIN_LENGTH,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("pin_continue_button")
            ) {
                Text(
                    when {
                        state.isBusy -> "Securing PIN…"
                        state.stage == SecurityStage.SETUP_CREATE_PIN -> "Next"
                        else -> "Confirm PIN"
                    }
                )
            }
            if (state.isChangePinFlow) {
                TextButton(
                    onClick = onCancelChangePin,
                    modifier = Modifier.testTag("pin_cancel_change_button")
                ) {
                    Text("Cancel")
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.biometricEnabled && biometricAvailable && state.lockoutRemainingSeconds == 0) {
                    OutlinedButton(
                        onClick = onTriggerBiometric,
                        modifier = Modifier.testTag("biometric_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = "Biometrics",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("Biometrics")
                    }
                } else {
                    Spacer(Modifier.size(1.dp))
                }

                TextButton(
                    onClick = onOpenRecoveryInput,
                    modifier = Modifier.testTag("forgot_pin_recovery_button")
                ) {
                    Text("Use Recovery Code")
                }
            }
        }
    }
}

@Composable
private fun RecoveryDisplayLayout(
    recoveryCode: String,
    confirmed: Boolean,
    onToggleConfirmed: (Boolean) -> Unit,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = "Recovery Code",
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(32.dp)
            )
        }

        Text(
            text = "Save Your Recovery Code",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Shown only once. Only its salted hash is stored on your device. Keep this code safe in case you forget your PIN.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        LedgerCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = recoveryCode,
                    style = MoneyTitleStyle,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("recovery_code_display")
                )
                OutlinedButton(
                    onClick = {
                        SensitiveClipboardHelper.copySensitive(context, "RupeeLedger Recovery Code", recoveryCode)
                        copied = true
                    },
                    modifier = Modifier.testTag("recovery_copy_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(if (copied) "Copied (clears in 60s)" else "Copy Code")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = confirmed,
                onCheckedChange = onToggleConfirmed,
                modifier = Modifier.testTag("recovery_confirm_checkbox")
            )
            Text(
                text = "I have saved this recovery code somewhere safe.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Button(
            onClick = onContinue,
            enabled = confirmed,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("recovery_continue_button")
        ) {
            Text("Continue to RupeeLedger")
        }
    }
}

@Composable
private fun RecoveryVerifyLayout(
    input: String,
    errorMessage: String?,
    lockoutSeconds: Int,
    isBusy: Boolean,
    onInputChange: (String) -> Unit,
    onVerify: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Recover Access",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = "Enter your recovery code (e.g. RL-XXXX-XXXX-XXXX) to reset your PIN.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        OutlinedTextField(
            value = input,
            onValueChange = onInputChange,
            enabled = lockoutSeconds == 0 && !isBusy,
            label = { Text("Recovery Code") },
            singleLine = true,
            textStyle = MoneyHeroStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("recovery_code_input")
        )

        if (errorMessage != null) {
            Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("recovery_error_text")
            )
        }

        Button(
            onClick = onVerify,
            enabled = input.isNotBlank() && lockoutSeconds == 0 && !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("recovery_verify_button")
        ) {
            Text(
                when {
                    lockoutSeconds > 0 -> "Locked (${lockoutSeconds}s)"
                    isBusy -> "Verifying…"
                    else -> "Verify & Reset PIN"
                }
            )
        }

        TextButton(
            onClick = onBack,
            modifier = Modifier.testTag("recovery_back_button")
        ) {
            Text("Back to PIN")
        }
    }
}
