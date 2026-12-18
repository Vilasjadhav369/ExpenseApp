package com.example.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.backup.BackupService
import com.example.backup.RecurringReminderWorker
import com.example.backup.WeeklyBackupWorker
import com.example.data.repository.AppPreferences
import com.example.data.repository.PreferencesRepository
import com.example.security.PinManager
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
    val hasAutoBackupPassphrase: Boolean = false
)

class SettingsViewModel(
    private val appContext: Context,
    private val preferencesRepository: PreferencesRepository,
    private val pinManager: PinManager,
    private val backupService: BackupService
) : ViewModel() {

    private val localStatus = MutableStateFlow(LocalStatus())

    private data class LocalStatus(
        val statusMessage: String? = null,
        val isError: Boolean = false,
        val isBusy: Boolean = false,
        val newlyGeneratedRecoveryCode: String? = null,
        val hasAutoBackupPassphrase: Boolean = false
    )

    init {
        localStatus.value = localStatus.value.copy(
            hasAutoBackupPassphrase = !pinManager.getAutoBackupPassphrase().isNullOrEmpty()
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
            hasAutoBackupPassphrase = status.hasAutoBackupPassphrase
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState()
    )

    fun clearStatusMessage() {
        localStatus.value = localStatus.value.copy(statusMessage = null, isError = false)
    }

    fun dismissRecoveryDialog() {
        localStatus.value = localStatus.value.copy(newlyGeneratedRecoveryCode = null)
    }

    fun regenerateRecoveryCode() {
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

    fun setAutoLockDelay(seconds: Int) {
        viewModelScope.launch { preferencesRepository.setAutoLockDelaySeconds(seconds) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBiometricEnabled(enabled) }
    }

    fun setScreenPrivacyEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setScreenPrivacyEnabled(enabled) }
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
                    statusMessage = "Encrypted backup exported successfully.",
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

    fun importEncryptedBackupFromUri(uri: Uri, password: String) {
        viewModelScope.launch {
            localStatus.value = localStatus.value.copy(isBusy = true, statusMessage = null)
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("Could not read selected backup file.")
                }
                withContext(Dispatchers.Default) {
                    backupService.importEncryptedJson(raw, password)
                }
            }.onSuccess { payload ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = "Restored ${payload.transactions.size} expenses, ${payload.moneyReceived.size} inflows, ${payload.people.size} people, and ${payload.recurringRules.size} reminders.",
                    isError = false
                )
            }.onFailure { err ->
                localStatus.value = localStatus.value.copy(
                    isBusy = false,
                    statusMessage = err.message ?: "Backup restore failed.",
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
                    statusMessage = "CSV transactions exported successfully.",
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
                    statusMessage = "Money Received CSV exported successfully.",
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
        viewModelScope.launch {
            runCatching {
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                appContext.contentResolver.takePersistableUriPermission(uri, flags)
            }
            pinManager.saveAutoBackupPassphrase(passphrase)
            preferencesRepository.setWeeklyAutoBackup(enabled = true, folderUri = uri.toString())
            WeeklyBackupWorker.scheduleWeekly(appContext)
            localStatus.value = localStatus.value.copy(
                hasAutoBackupPassphrase = true,
                statusMessage = "Weekly encrypted auto-backup scheduled to selected folder.",
                isError = false
            )
        }
    }

    fun toggleWeeklyAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            val prefs = uiState.value.prefs
            if (enabled) {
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
                    statusMessage = "Weekly auto-backup enabled.",
                    isError = false
                )
            } else {
                preferencesRepository.setWeeklyAutoBackup(enabled = false)
                WeeklyBackupWorker.cancelWeekly(appContext)
                localStatus.value = localStatus.value.copy(
                    statusMessage = "Weekly auto-backup paused.",
                    isError = false
                )
            }
        }
    }

    class Factory(
        private val appContext: Context,
        private val preferencesRepository: PreferencesRepository,
        private val pinManager: PinManager,
        private val backupService: BackupService
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(appContext, preferencesRepository, pinManager, backupService) as T
        }
    }
}
