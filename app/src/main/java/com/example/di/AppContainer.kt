package com.example.di

import android.content.Context
import com.example.backup.BackupService
import com.example.backup.PreImportSnapshotStore
import com.example.backup.WeeklyBackupWorker
import com.example.data.db.RupeeLedgerDatabase
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.security.EncryptedSharedPreferencesSecretStore
import com.example.security.PinManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: RupeeLedgerDatabase by lazy {
        RupeeLedgerDatabase.create(appContext)
    }

    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(appContext)
    }

    val ledgerRepository: LedgerRepository by lazy {
        LedgerRepository(database).apply {
            onDataCommitted = {
                backgroundScope.launch {
                    runCatching {
                        preferencesRepository.markPendingBackupChanges(true)
                        val prefs = preferencesRepository.preferencesFlow.first()
                        if (prefs.weeklyAutoBackupEnabled && !prefs.autoBackupFolderUri.isNullOrBlank()) {
                            WeeklyBackupWorker.enqueueDebounced(appContext)
                        }
                    }
                }
            }
        }
    }

    val pinManager: PinManager by lazy {
        PinManager(EncryptedSharedPreferencesSecretStore(appContext))
    }

    val backupService: BackupService by lazy {
        BackupService(ledgerRepository)
    }

    val preImportSnapshotStore: PreImportSnapshotStore by lazy {
        PreImportSnapshotStore(appContext)
    }
}
