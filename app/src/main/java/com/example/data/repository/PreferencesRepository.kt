package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.rupeeLedgerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "rupee_ledger_prefs"
)

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val autoLockDelaySeconds: Int = 30,
    val biometricEnabled: Boolean = false,
    val screenPrivacyEnabled: Boolean = !BuildConfig.DEBUG,
    val weeklyAutoBackupEnabled: Boolean = false,
    val autoBackupFolderUri: String? = null,
    val lastBackupTimestampMillis: Long = 0L,
    val recurringRemindersEnabled: Boolean = false,
    val autoRolloverBudgetsEnabled: Boolean = true,
    val rolledOverBudgetMonths: Set<String> = emptySet()
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_LOCK_DELAY = intPreferencesKey("auto_lock_delay_seconds")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val SCREEN_PRIVACY = booleanPreferencesKey("screen_privacy_enabled")
        val WEEKLY_AUTO_BACKUP = booleanPreferencesKey("weekly_auto_backup_enabled")
        val AUTO_BACKUP_URI = stringPreferencesKey("auto_backup_folder_uri")
        val LAST_BACKUP_TS = longPreferencesKey("last_backup_timestamp")
        val RECURRING_REMINDERS = booleanPreferencesKey("recurring_reminders_enabled")
        val AUTO_ROLLOVER_BUDGETS = booleanPreferencesKey("auto_rollover_budgets_enabled")
        val ROLLED_OVER_MONTHS = stringSetPreferencesKey("rolled_over_budget_months")
    }

    val preferencesFlow: Flow<AppPreferences> = context.rupeeLedgerDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: AppThemeMode.LIGHT.name
        val themeMode = runCatching { AppThemeMode.valueOf(themeStr) }.getOrDefault(AppThemeMode.LIGHT)
        AppPreferences(
            themeMode = themeMode,
            autoLockDelaySeconds = prefs[Keys.AUTO_LOCK_DELAY] ?: 30,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            screenPrivacyEnabled = prefs[Keys.SCREEN_PRIVACY] ?: !BuildConfig.DEBUG,
            weeklyAutoBackupEnabled = prefs[Keys.WEEKLY_AUTO_BACKUP] ?: false,
            autoBackupFolderUri = prefs[Keys.AUTO_BACKUP_URI],
            lastBackupTimestampMillis = prefs[Keys.LAST_BACKUP_TS] ?: 0L,
            recurringRemindersEnabled = prefs[Keys.RECURRING_REMINDERS] ?: false,
            autoRolloverBudgetsEnabled = prefs[Keys.AUTO_ROLLOVER_BUDGETS] ?: true,
            rolledOverBudgetMonths = prefs[Keys.ROLLED_OVER_MONTHS] ?: emptySet()
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.rupeeLedgerDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoLockDelaySeconds(seconds: Int) {
        context.rupeeLedgerDataStore.edit { it[Keys.AUTO_LOCK_DELAY] = seconds }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setScreenPrivacyEnabled(enabled: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.SCREEN_PRIVACY] = enabled }
    }

    suspend fun setWeeklyAutoBackup(enabled: Boolean, folderUri: String? = null) {
        context.rupeeLedgerDataStore.edit { prefs ->
            prefs[Keys.WEEKLY_AUTO_BACKUP] = enabled
            if (folderUri != null) {
                prefs[Keys.AUTO_BACKUP_URI] = folderUri
            }
        }
    }

    suspend fun setAutoBackupFolderUri(folderUri: String?) {
        context.rupeeLedgerDataStore.edit { prefs ->
            if (folderUri == null) prefs.remove(Keys.AUTO_BACKUP_URI)
            else prefs[Keys.AUTO_BACKUP_URI] = folderUri
        }
    }

    suspend fun recordLastBackupTimestamp(timestampMillis: Long) {
        context.rupeeLedgerDataStore.edit { it[Keys.LAST_BACKUP_TS] = timestampMillis }
    }

    suspend fun setRecurringRemindersEnabled(enabled: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.RECURRING_REMINDERS] = enabled }
    }

    suspend fun setAutoRolloverBudgetsEnabled(enabled: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.AUTO_ROLLOVER_BUDGETS] = enabled }
    }

    suspend fun markMonthRolledOver(yearMonthStorageKey: String) {
        context.rupeeLedgerDataStore.edit { prefs ->
            val current = prefs[Keys.ROLLED_OVER_MONTHS] ?: emptySet()
            prefs[Keys.ROLLED_OVER_MONTHS] = current + yearMonthStorageKey
        }
    }
}
