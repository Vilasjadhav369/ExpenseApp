package com.example.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.PreferencesRepository
import com.example.security.PinManager
import com.example.security.PinVerifyResult
import com.example.security.RecoveryVerifyResult
import com.example.security.VaultHealthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SecurityStage {
    SETUP_CREATE_PIN,
    SETUP_CONFIRM_PIN,
    SETUP_SHOW_RECOVERY,
    LOCKED,
    RECOVERY_INPUT,
    UNLOCKED
}

data class SecurityUiState(
    val stage: SecurityStage = SecurityStage.SETUP_CREATE_PIN,
    val enteredPin: String = "",
    val firstPinDraft: String = "",
    val generatedRecoveryCode: String = "",
    val recoverySavedConfirmed: Boolean = false,
    val recoveryInputText: String = "",
    val errorMessage: String? = null,
    val errorNonce: Int = 0,
    val lockoutRemainingSeconds: Int = 0,
    val recoveryLockoutRemainingSeconds: Int = 0,
    val biometricEnabled: Boolean = false,
    val expectedPinLength: Int = 4,
    val isChangePinFlow: Boolean = false,
    val isBusy: Boolean = false,
    val vaultHealth: VaultHealthState = VaultHealthState.Healthy
)

class SecurityViewModel(
    private val pinManager: PinManager,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(initialState())
    val uiState: StateFlow<SecurityUiState> = _uiState.asStateFlow()

    private var lastBackgroundMillis: Long = 0L
    private var lockoutTickerJob: Job? = null
    private var recoveryLockoutTickerJob: Job? = null

    init {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(biometricEnabled = prefs.biometricEnabled) }
            }
        }
        refreshLockoutTickerIfNeeded()
        refreshRecoveryLockoutTickerIfNeeded()
    }

    private fun initialState(): SecurityUiState {
        val health = pinManager.vaultHealth
        val configured = pinManager.isPinConfigured()
        val lockoutSec = ((pinManager.getRemainingLockoutMillis() + 999L) / 1000L).toInt()
        val recoveryLockoutSec = ((pinManager.getRemainingRecoveryLockoutMillis() + 999L) / 1000L).toInt()
        val startStage = when {
            health is VaultHealthState.Degraded -> SecurityStage.LOCKED
            configured -> SecurityStage.LOCKED
            else -> SecurityStage.SETUP_CREATE_PIN
        }
        return SecurityUiState(
            stage = startStage,
            lockoutRemainingSeconds = lockoutSec,
            recoveryLockoutRemainingSeconds = recoveryLockoutSec,
            expectedPinLength = pinManager.getPinLength(),
            vaultHealth = health
        )
    }

    fun onAppBackgrounded(nowMillis: Long = System.currentTimeMillis()) {
        if (_uiState.value.stage == SecurityStage.UNLOCKED) {
            lastBackgroundMillis = nowMillis
        }
    }

    fun onAppForegrounded(nowMillis: Long = System.currentTimeMillis()) {
        val current = _uiState.value
        if (current.stage != SecurityStage.UNLOCKED || !pinManager.isPinConfigured()) return
        if (lastBackgroundMillis == 0L) return

        viewModelScope.launch {
            val delaySec = preferencesRepository.preferencesFlow.first().autoLockDelaySeconds
            val elapsedMillis = nowMillis - lastBackgroundMillis
            if (elapsedMillis >= delaySec * 1000L) {
                lockNow()
            }
            lastBackgroundMillis = 0L
        }
    }

    fun lockNow() {
        if (!pinManager.isPinConfigured()) return
        _uiState.update {
            it.copy(
                stage = SecurityStage.LOCKED,
                enteredPin = "",
                errorMessage = null,
                expectedPinLength = pinManager.getPinLength(),
                vaultHealth = pinManager.vaultHealth
            )
        }
        refreshLockoutTickerIfNeeded()
    }

    fun continueDespiteVaultError() {
        if (pinManager.vaultHealth is VaultHealthState.Degraded) {
            _uiState.update {
                it.copy(
                    stage = SecurityStage.UNLOCKED,
                    errorMessage = null
                )
            }
        }
    }

    fun startChangePinFlow() {
        if (!pinManager.isVaultHealthy) {
            triggerError("Secure credential storage is unavailable. Cannot change PIN right now.")
            return
        }
        _uiState.update {
            it.copy(
                stage = SecurityStage.SETUP_CREATE_PIN,
                enteredPin = "",
                firstPinDraft = "",
                errorMessage = null,
                isChangePinFlow = true
            )
        }
    }

    fun cancelChangePinFlow() {
        if (_uiState.value.isChangePinFlow) {
            _uiState.update {
                it.copy(
                    stage = SecurityStage.UNLOCKED,
                    enteredPin = "",
                    firstPinDraft = "",
                    errorMessage = null,
                    isChangePinFlow = false
                )
            }
        }
    }

    fun onPinDigit(digit: Char) {
        val state = _uiState.value
        if (state.isBusy) return
        if (!pinManager.isVaultHealthy) return
        if (state.stage == SecurityStage.LOCKED && state.lockoutRemainingSeconds > 0) return
        if (state.enteredPin.length >= PinManager.MAX_PIN_LENGTH) return

        val updatedPin = state.enteredPin + digit
        _uiState.update { it.copy(enteredPin = updatedPin, errorMessage = null) }

        if (state.stage == SecurityStage.LOCKED && updatedPin.length == state.expectedPinLength) {
            submitLockedPin(updatedPin)
        }
    }

    fun onPinBackspace() {
        if (_uiState.value.isBusy) return
        _uiState.update {
            it.copy(enteredPin = it.enteredPin.dropLast(1), errorMessage = null)
        }
    }

    fun onSubmitSetupPin() {
        val state = _uiState.value
        if (state.isBusy) return
        if (!pinManager.isVaultHealthy) {
            triggerError("Secure credential storage is unavailable.")
            return
        }
        when (state.stage) {
            SecurityStage.SETUP_CREATE_PIN -> {
                if (state.enteredPin.length !in PinManager.MIN_PIN_LENGTH..PinManager.MAX_PIN_LENGTH) {
                    triggerError("Enter 4 to 6 digits.")
                    return
                }
                _uiState.update {
                    it.copy(
                        stage = SecurityStage.SETUP_CONFIRM_PIN,
                        firstPinDraft = state.enteredPin,
                        enteredPin = "",
                        errorMessage = null
                    )
                }
            }

            SecurityStage.SETUP_CONFIRM_PIN -> {
                if (state.enteredPin != state.firstPinDraft) {
                    _uiState.update {
                        it.copy(
                            stage = SecurityStage.SETUP_CREATE_PIN,
                            firstPinDraft = "",
                            enteredPin = "",
                            errorMessage = "PINs did not match. Please enter your new PIN again.",
                            errorNonce = it.errorNonce + 1
                        )
                    }
                    return
                }
                val confirmedPin = state.enteredPin
                val isChangeFlow = state.isChangePinFlow
                _uiState.update { it.copy(isBusy = true, errorMessage = null) }
                viewModelScope.launch {
                    runCatching {
                        if (isChangeFlow) {
                            withContext(Dispatchers.Default) { pinManager.updatePin(confirmedPin) }
                            null
                        } else {
                            withContext(Dispatchers.Default) {
                                pinManager.setupPinAndGenerateRecovery(confirmedPin)
                            }
                        }
                    }.onSuccess { generatedCode ->
                        if (generatedCode == null) {
                            _uiState.update {
                                it.copy(
                                    stage = SecurityStage.UNLOCKED,
                                    enteredPin = "",
                                    firstPinDraft = "",
                                    expectedPinLength = confirmedPin.length,
                                    errorMessage = null,
                                    isChangePinFlow = false,
                                    isBusy = false
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(
                                    stage = SecurityStage.SETUP_SHOW_RECOVERY,
                                    enteredPin = "",
                                    firstPinDraft = "",
                                    generatedRecoveryCode = generatedCode,
                                    recoverySavedConfirmed = false,
                                    expectedPinLength = confirmedPin.length,
                                    errorMessage = null,
                                    isBusy = false
                                )
                            }
                        }
                    }.onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isBusy = false,
                                errorMessage = err.message ?: "Failed to secure PIN.",
                                errorNonce = it.errorNonce + 1
                            )
                        }
                    }
                }
            }

            SecurityStage.LOCKED -> {
                if (state.enteredPin.length >= PinManager.MIN_PIN_LENGTH) {
                    submitLockedPin(state.enteredPin)
                }
            }

            else -> Unit
        }
    }

    fun toggleRecoverySaved(checked: Boolean) {
        _uiState.update { it.copy(recoverySavedConfirmed = checked) }
    }

    fun completeRecoveryStep() {
        if (!_uiState.value.recoverySavedConfirmed) return
        _uiState.update {
            it.copy(
                stage = SecurityStage.UNLOCKED,
                generatedRecoveryCode = "",
                recoverySavedConfirmed = false,
                errorMessage = null
            )
        }
    }

    fun onBiometricSuccess() {
        _uiState.update {
            it.copy(
                stage = SecurityStage.UNLOCKED,
                enteredPin = "",
                errorMessage = null,
                lockoutRemainingSeconds = 0
            )
        }
    }

    fun onBiometricError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun openRecoveryInput() {
        _uiState.update {
            it.copy(
                stage = SecurityStage.RECOVERY_INPUT,
                recoveryInputText = "",
                errorMessage = null
            )
        }
        refreshRecoveryLockoutTickerIfNeeded()
    }

    fun closeRecoveryInput() {
        _uiState.update {
            it.copy(
                stage = SecurityStage.LOCKED,
                recoveryInputText = "",
                errorMessage = null
            )
        }
        refreshLockoutTickerIfNeeded()
    }

    fun onRecoveryInputChanged(text: String) {
        _uiState.update { it.copy(recoveryInputText = text, errorMessage = null) }
    }

    fun verifyRecoveryCode() {
        val state = _uiState.value
        if (state.isBusy || state.recoveryLockoutRemainingSeconds > 0) return
        val input = state.recoveryInputText
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.Default) {
                pinManager.verifyRecoveryCodeWithThrottle(input)
            }) {
                is RecoveryVerifyResult.Success -> {
                    _uiState.update {
                        it.copy(
                            stage = SecurityStage.SETUP_CREATE_PIN,
                            enteredPin = "",
                            firstPinDraft = "",
                            recoveryInputText = "",
                            errorMessage = null,
                            recoveryLockoutRemainingSeconds = 0,
                            isChangePinFlow = false,
                            isBusy = false
                        )
                    }
                }
                is RecoveryVerifyResult.InvalidCode -> {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            errorMessage = "Invalid recovery code. ${result.attemptsRemainingBeforeLockout} attempts left before cooldown.",
                            errorNonce = it.errorNonce + 1
                        )
                    }
                }
                is RecoveryVerifyResult.LockedOut -> {
                    val seconds = ((result.remainingMillis + 999L) / 1000L).toInt()
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            recoveryLockoutRemainingSeconds = seconds,
                            errorMessage = "Too many invalid recovery attempts. Try again in ${seconds}s.",
                            errorNonce = it.errorNonce + 1
                        )
                    }
                    refreshRecoveryLockoutTickerIfNeeded()
                }
            }
        }
    }

    private fun submitLockedPin(pin: String) {
        _uiState.update { it.copy(isBusy = true, errorMessage = null) }
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.Default) { pinManager.verifyPin(pin) }) {
                is PinVerifyResult.Success -> {
                    _uiState.update {
                        it.copy(
                            stage = SecurityStage.UNLOCKED,
                            enteredPin = "",
                            errorMessage = null,
                            lockoutRemainingSeconds = 0,
                            isBusy = false
                        )
                    }
                }

                is PinVerifyResult.WrongPin -> {
                    _uiState.update {
                        it.copy(
                            enteredPin = "",
                            errorMessage = "Incorrect PIN. ${result.attemptsRemainingBeforeLockout} attempts left before cooldown.",
                            errorNonce = it.errorNonce + 1,
                            isBusy = false
                        )
                    }
                }

                is PinVerifyResult.LockedOut -> {
                    val seconds = ((result.remainingMillis + 999L) / 1000L).toInt()
                    _uiState.update {
                        it.copy(
                            enteredPin = "",
                            lockoutRemainingSeconds = seconds,
                            errorMessage = "Too many failed attempts. Locked for ${seconds}s.",
                            errorNonce = it.errorNonce + 1,
                            isBusy = false
                        )
                    }
                    refreshLockoutTickerIfNeeded()
                }
            }
        }
    }

    private fun triggerError(message: String) {
        _uiState.update {
            it.copy(errorMessage = message, errorNonce = it.errorNonce + 1)
        }
    }

    private fun refreshLockoutTickerIfNeeded() {
        lockoutTickerJob?.cancel()
        val remaining = pinManager.getRemainingLockoutMillis()
        if (remaining <= 0L) {
            _uiState.update { it.copy(lockoutRemainingSeconds = 0) }
            return
        }
        lockoutTickerJob = viewModelScope.launch {
            while (true) {
                val remMs = pinManager.getRemainingLockoutMillis()
                if (remMs <= 0L) {
                    _uiState.update { it.copy(lockoutRemainingSeconds = 0, errorMessage = null) }
                    break
                }
                val sec = ((remMs + 999L) / 1000L).toInt()
                _uiState.update {
                    it.copy(
                        lockoutRemainingSeconds = sec,
                        errorMessage = "Too many incorrect attempts. Try again in ${sec}s."
                    )
                }
                delay(500L)
            }
        }
    }

    private fun refreshRecoveryLockoutTickerIfNeeded() {
        recoveryLockoutTickerJob?.cancel()
        val remaining = pinManager.getRemainingRecoveryLockoutMillis()
        if (remaining <= 0L) {
            _uiState.update { it.copy(recoveryLockoutRemainingSeconds = 0) }
            return
        }
        recoveryLockoutTickerJob = viewModelScope.launch {
            while (true) {
                val remMs = pinManager.getRemainingRecoveryLockoutMillis()
                if (remMs <= 0L) {
                    _uiState.update { it.copy(recoveryLockoutRemainingSeconds = 0, errorMessage = null) }
                    break
                }
                val sec = ((remMs + 999L) / 1000L).toInt()
                _uiState.update {
                    it.copy(
                        recoveryLockoutRemainingSeconds = sec,
                        errorMessage = "Too many invalid recovery attempts. Try again in ${sec}s."
                    )
                }
                delay(500L)
            }
        }
    }

    class Factory(
        private val pinManager: PinManager,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SecurityViewModel(pinManager, preferencesRepository) as T
        }
    }
}
