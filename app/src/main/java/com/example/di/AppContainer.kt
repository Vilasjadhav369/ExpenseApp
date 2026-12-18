package com.example.di

import android.content.Context
import com.example.backup.BackupService
import com.example.data.db.RupeeLedgerDatabase
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.security.EncryptedSharedPreferencesSecretStore
import com.example.security.PinManager

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val database: RupeeLedgerDatabase by lazy {
        RupeeLedgerDatabase.create(appContext)
    }

    val ledgerRepository: LedgerRepository by lazy {
        LedgerRepository(database)
    }

    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(appContext)
    }

    val pinManager: PinManager by lazy {
        PinManager(EncryptedSharedPreferencesSecretStore(appContext))
    }

    val backupService: BackupService by lazy {
        BackupService(ledgerRepository)
    }
}
