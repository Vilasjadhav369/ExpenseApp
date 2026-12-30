package com.example.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.backup.AesGcmBackupCrypto
import com.example.backup.BackupService
import com.example.backup.PreImportSnapshotStore
import com.example.backup.RecurringReminderWorker
import com.example.backup.ValidatedBackup
import com.example.backup.VerifiedBackupOutcome
import com.example.backup.WeeklyBackupWorker
import com.example.data.repository.AppPreferences
import com.example.data.repository.PreferencesRepository
import com.example.security.PinManager
import com.example.security.VaultHealthState
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val prefs: AppPreferences = AppPreferences(),
    val statusMessage: String? = null,
    val isError: Boolean = false,
    val isBusy: Boolean = false,
    val newlyGeneratedRecoveryCode: String? = null,
    val hasAutoBackupPassphrase: Boolean = false,
    val vaultHealth: VaultHealthState = VaultHealthState.Healthy,
    val pendingImportPreview: ValidatedBackup? = null,
    val canRestorePreImportSnapshot: Boolean = false
)

class SettingsViewModel(
    private val appContext: Context,
    private val preferencesRepository: PreferencesRepository,
    private val pinManager: PinManager,
    private val backupService: BackupService,
    private val preImportSnapshotStore: PreImportSnapshotStore = PreImportSnapshotStore(appContext)
) : ViewModel() {

    private val localStatus = MutableStateFlow(LocalStatus())

    private data class LocalStatus(
        val statusMessage: String? = null,
        val isError: Boolean = false,
        val isBusy: Boolean = false,
        val newlyGeneratedRecoveryCode: String? = null,
        val hasAutoBackupPassphrase: Boolean = false,
        val pendingImportPreview: ValidatedBackup? = null,
        val canRestorePreImportSnapshot: Boolean = false
    )

    init {
        localStatus.value = localStatus.value.copy(
            hasAutoBackupPassphrase = !pinManager.getAutoBackupPassphrase().isNullOrEmpty(),
            canRestorePreImportSnapshot = preImportSnapshotStore.hasValidSnapshot()
        )
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferencesFlow,
        localStatus
    ) { prefs, status ->
        SettingsUiState(
            prefs = prefs,
            statusMessage = status.statusMessage,
            isError = status.isError,
            isBusy = status.isBusy,
            newlyGeneratedRecoveryCode = status.newlyGeneratedRecoveryCode,
            hasAutoBackupPassphrase = status.hasAutoBackupPassphrase,
            vaultHealth = pinManager.vaultHealth,
            pendingImportPreview = status.pendingImportPreview,
            canRestorePreImportSnapshot = status.canRestorePreImportSnapshot
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(vaultHealth = pinManager.vaultHealth)
    )

    fun clearStatusMessage() {
        localStatus.value = localStatus.value.copy(statusMessage = null, isError = false)
    }

    fun dismissRecoveryDialog() {
        localStatus.value = localStatus.value.copy(newlyGeneratedRecoveryCode = null)
    }

    fun regenerateRecoveryCode() {
        if (!pinManager.isVaultHealthy) {
            localStatus.value = localStatus.value.copy(
                statusMessage = "Secure credential storage is unavailable. Cannot regenerate recovery code.",
                isError = true
            )
            return
        }
        val code = pinManager.regenerateRecoveryCode()
        localStatus.value = localStatus.value.copy(
            newlyGeneratedRecoveryCode = code,
            statusMessage = "New recovery code generated. Previous code is invalidated.",
            isError = false
        )
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColorEnabled(enabled) }
    }

    fun setBudgetAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBudgetAlertsEnabled(enabled) }
    }

    fun setMonthEndSummaryEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setMonthEndSummaryEnabled(enabled) }
    }

    fun replayOnboarding() {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(false) }
    }

    fun setAutoLockDelay(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setAutoLockDelaySeconds(seconds) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBiometricEnabled(enabled) }
    }

    fun setScreenPrivacyEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setScreenPrivacyEnabled(enabled) }
    }

    fun setHideNotificationAmounts(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHideNotificationAmounts(enabled) }
    }

    fun setAutoRolloverBudgetsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoRolloverBudgetsEnabled(enabled)
            localStatus.value = localStatus.value.copy(
                statusMessage = if (enabled) {
                    "New months will auto-copy budget limits from the prior month."
                } else {
                    "Automatic monthly budget rollover paused."
                },
                isError = false
            )
        }
    }

    fun exportEncryptedBackupToUri(uri: Uri, password: String) {
        if (password.length < AesGcmBackupCrypto.MIN_PASSWORD_LENGTH) {
            localStatus.value = localStatus.value.copy(
                statusMessage = "Backup password must be at least ${AesGcmBackupCrypto.MIN_PASSWORD_LENGTH} characters.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            localStatus.value = localStatus.value.copy(isBusy = true, statusMessage = null)
            runCatching {
                val encryptedJson = withContext(Dispatchers.Default) {
                    backupService.exportEncryptedJson(password)
                }
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encryptedJson.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Could not open destination file for writing.")
                }
                preferencesRepository.recordLastBackupTimestamp(System.currentTimeMillis())
            }.onSuccess {
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = "Encrypted backup exported successfully (compact AES-256-GCM format).",
                    isError = false
                )
            }.onFailure { err ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = err.message ?: "Backup export failed.",
                    isError = true
                )
            }
        }
    }

    /**
     * Step 1 of safe restore: decrypts and semantically validates the backup WITHOUT modifying the DB.
     */
    fun prepareEncryptedBackupImport(uri: Uri, password: String) {
        viewModelScope.launch {
            localStatus.value = localStatus.value.copy(isBusy = true, statusMessage = null, pendingImportPreview = null)
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("Could not read selected backup file.")
                }
                withContext(Dispatchers.Default) {
                    backupService.decryptAndValidate(raw, password)
                }
            }.onSuccess { validated ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    pendingImportPreview = validated,
                    isError = false
                )
            }.onFailure { err ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    pendingImportPreview = null,
                    statusMessage = err.message ?: "Backup validation failed. No existing data was changed.",
                    isError = true
                )
            }
        }
    }

    fun cancelPendingBackupImport() {
        localStatus.value = localStatus.value.copy(pendingImportPreview = null)
    }

    /**
     * Step 2 of safe restore: saves an in-memory pre-import safety snapshot and atomically applies
     * the validated backup payload.
     */
    fun confirmPendingBackupImport() {
        val pending = localStatus.value.pendingImportPreview ?: return
        viewModelScope.launch {
            localStatus.value = localStatus.value.copy(isBusy = true, pendingImportPreview = null, statusMessage = null)
            runCatching {
                val createdAt = System.currentTimeMillis()
                val previousSnapshot = withContext(Dispatchers.Default) {
                    backupService.applyValidatedBackupWithSnapshot(pending.payload)
                }
                withContext(Dispatchers.IO) {
                    preImportSnapshotStore.save(previousSnapshot, createdAt)
                }
                preferencesRepository.recordPreImportUndoCreated(createdAt)
            }.onSuccess {
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    canRestorePreImportSnapshot = true,
                    statusMessage = "Restored ${pending.summary.transactionCount} expenses, ${pending.summary.moneyReceivedCount} inflows, ${pending.summary.peopleCount} people, and ${pending.summary.recurringRuleCount} reminders. A 7-day Undo snapshot of your previous data is saved on this device.",
                    isError = false
                )
            }.onFailure { err ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = err.message ?: "Backup restore failed. Previous data was kept.",
                    isError = true
                )
            }
        }
    }

    fun restorePreImportSnapshot() {
        viewModelScope.launch {
            localStatus.value = localStatus.value.copy(isBusy = true, statusMessage = null)
            runCatching {
                val stored = withContext(Dispatchers.IO) { preImportSnapshotStore.load() }
                    ?: error("Pre-import safety snapshot has expired or is no longer available.")
                withContext(Dispatchers.Default) {
                    backupService.restoreSnapshot(stored.snapshot)
                }
                withContext(Dispatchers.IO) {
                    preImportSnapshotStore.clear()
                }
                preferencesRepository.clearPreImportUndo()
            }.onSuccess {
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    canRestorePreImportSnapshot = false,
                    statusMessage = "Previous data restored from 7-day safety snapshot.",
                    isError = false
                )
            }.onFailure { err ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    canRestorePreImportSnapshot = preImportSnapshotStore.hasValidSnapshot(),
                    statusMessage = err.message ?: "Could not restore previous snapshot.",
                    isError = true
                )
            }
        }
    }

    fun exportCsvToUri(uri: Uri) {
        viewModelScope.launch {
            localStatus.value = localStatus.value.copy(isBusy = true, statusMessage = null)
            runCatching {
                val csv = withContext(Dispatchers.Default) {
                    backupService.exportTransactionsCsv()
                }
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Could not open destination CSV file.")
                }
            }.onSuccess {
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = "CSV transactions exported safely (formula-injection protected).",
                    isError = false
                )
            }.onFailure { err ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = err.message ?: "CSV export failed.",
                    isError = true
                )
            }
        }
    }

    fun exportMoneyReceivedCsvToUri(uri: Uri) {
        viewModelScope.launch {
            localStatus.value = localStatus.value.copy(isBusy = true, statusMessage = null)
            runCatching {
                val csv = withContext(Dispatchers.Default) {
                    backupService.exportMoneyReceivedCsv()
                }
                withContext(Dispatchers.IO) {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Could not open destination CSV file.")
                }
            }.onSuccess {
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = "Money Received CSV exported safely (formula-injection protected).",
                    isError = false
                )
            }.onFailure { err ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = err.message ?: "Money Received CSV export failed.",
                    isError = true
                )
            }
        }
    }

    fun toggleRecurringReminders(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setRecurringRemindersEnabled(enabled)
            if (enabled) {
                RecurringReminderWorker.scheduleDaily(appContext)
                localStatus.value = localStatus.value.copy(
                    statusMessage = "Daily recurring & allowance reminders enabled.",
                    isError = false
                )
            } else {
                RecurringReminderWorker.cancelDaily(appContext)
                localStatus.value = localStatus.value.copy(
                    statusMessage = "Daily reminder notifications paused.",
                    isError = false
                )
            }
        }
    }

    fun onAutoBackupFolderChosen(uri: Uri, passphrase: String) {
        if (!pinManager.isVaultHealthy) {
            localStatus.value = localStatus.value.copy(
                statusMessage = "Secure credential storage is unavailable. Cannot store auto-backup passphrase unencrypted.",
                isError = true
            )
            return
        }
        if (passphrase.length < PinManager.MIN_AUTO_BACKUP_PASSPHRASE_LENGTH) {
            localStatus.value = localStatus.value.copy(
                statusMessage = "Auto-backup passphrase must be at least ${PinManager.MIN_AUTO_BACKUP_PASSPHRASE_LENGTH} characters.",
                isError = true
            )
            return
        }
        viewModelScope.launch {
            localStatus.value = localStatus.value.copy(isBusy = true, statusMessage = null)
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                appContext.contentResolver.takePersistableUriPermission(uri, flags)
            }
            pinManager.saveAutoBackupPassphrase(passphrase)
            preferencesRepository.setWeeklyAutoBackup(enabled = true, folderUri = uri.toString())
            WeeklyBackupWorker.scheduleWeekly(appContext)
            val outcome = withContext(Dispatchers.IO) {
                WeeklyBackupWorker.runVerifiedBackup(
                    context = appContext,
                    backupService = backupService,
                    preferencesRepository = preferencesRepository,
                    folderUriString = uri.toString(),
                    passphrase = passphrase,
                    vaultHealthy = pinManager.isVaultHealthy
                )
            }
            val (msg, isErr) = when (outcome) {
                is VerifiedBackupOutcome.Success ->
                    "Auto-backup enabled and Snapshot #1 verified (${outcome.summary.transactionCount} expenses). Keeps latest ${WeeklyBackupWorker.MAX_RETAINED_BACKUPS} verified copies." to false
                is VerifiedBackupOutcome.RetryableFailure ->
                    "Folder saved, but Snapshot #1 needs retry: ${outcome.reason}" to true
                is VerifiedBackupOutcome.ActionNeeded ->
                    "Folder saved, action needed: ${outcome.reason}" to true
            }
            localStatus.value = localStatus.value.copy(
                isBusy = false,
                hasAutoBackupPassphrase = true,
                statusMessage = msg,
                isError = isErr
            )
        }
    }

    fun runBackupNow() {
        viewModelScope.launch {
            val prefs = uiState.value.prefs
            localStatus.value = localStatus.value.copy(isBusy = true, statusMessage = null)
            val outcome = withContext(Dispatchers.IO) {
                WeeklyBackupWorker.runVerifiedBackup(
                    context = appContext,
                    backupService = backupService,
                    preferencesRepository = preferencesRepository,
                    folderUriString = prefs.autoBackupFolderUri,
                    passphrase = if (pinManager.isVaultHealthy) pinManager.getAutoBackupPassphrase() else null,
                    vaultHealthy = pinManager.isVaultHealthy
                )
            }
            val (msg, isErr) = when (outcome) {
                is VerifiedBackupOutcome.Success ->
                    "Backup verified (${outcome.summary.transactionCount} expenses, ${outcome.summary.peopleCount} people)." to false
                is VerifiedBackupOutcome.RetryableFailure ->
                    "Backup verification failed: ${outcome.reason}" to true
                is VerifiedBackupOutcome.ActionNeeded ->
                    outcome.reason to true
            }
            localStatus.value = localStatus.value.copy(
                isBusy = false,
                statusMessage = msg,
                isError = isErr
            )
        }
    }

    fun toggleWeeklyAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            val prefs = uiState.value.prefs
            if (enabled) {
                if (!pinManager.isVaultHealthy) {
                    localStatus.value = localStatus.value.copy(
                        statusMessage = "Secure credential storage is unavailable.",
                        isError = true
                    )
                    return@launch
                }
                if (prefs.autoBackupFolderUri.isNullOrEmpty() || pinManager.getAutoBackupPassphrase().isNullOrEmpty()) {
                    localStatus.value = localStatus.value.copy(
                        statusMessage = "Choose a backup folder and passphrase first.",
                        isError = true
                    )
                    return@launch
                }
                preferencesRepository.setWeeklyAutoBackup(enabled = true)
                WeeklyBackupWorker.scheduleWeekly(appContext)
                localStatus.value = localStatus.value.copy(
                    statusMessage = "Auto-backup enabled.",
                    isError = false
                )
            } else {
                preferencesRepository.setWeeklyAutoBackup(enabled = false)
                WeeklyBackupWorker.cancelWeekly(appContext)
                localStatus.value = localStatus.value.copy(
                    statusMessage = "Auto-backup paused.",
                    isError = false
                )
            }
        }
    }

    class Factory(
        private val appContext: Context,
        private val preferencesRepository: PreferencesRepository,
        private val pinManager: PinManager,
        private val backupService: BackupService,
        private val preImportSnapshotStore: PreImportSnapshotStore = PreImportSnapshotStore(appContext)
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                appContext,
                preferencesRepository,
                pinManager,
                backupService,
                preImportSnapshotStore
            ) as T
        }
    }
}
