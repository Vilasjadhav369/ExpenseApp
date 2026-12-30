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

enum class AutoBackupRunStatus {
    NEVER,
    BACKING_UP,
    SUCCESS,
    RETRYING,
    FAILED
}

data class ExpenseDraft(
    val amountInput: String = "",
    val note: String = "",
    val categoryId: Long? = null,
    val accountId: Long? = null
) {
    val hasContent: Boolean
        get() = amountInput.isNotBlank() || note.isNotBlank()
}

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = false,
    val balanceHidden: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val displayName: String = "",
    val autoLockDelaySeconds: Int = 30,
    val biometricEnabled: Boolean = false,
    val screenPrivacyEnabled: Boolean = !BuildConfig.DEBUG,
    val hideNotificationAmounts: Boolean = true,
    val budgetAlertsEnabled: Boolean = true,
    val monthEndSummaryEnabled: Boolean = true,
    val alertedBudgetThresholdKeys: Set<String> = emptySet(),
    val lastMonthSummaryNotified: String = "",
    val weeklyAutoBackupEnabled: Boolean = false,
    val autoBackupFolderUri: String? = null,
    val lastBackupTimestampMillis: Long = 0L,
    val lastVerifiedBackupTimestampMillis: Long = 0L,
    val hasPendingBackupChanges: Boolean = false,
    val lastAutoBackupStatus: AutoBackupRunStatus = AutoBackupRunStatus.NEVER,
    val lastAutoBackupError: String? = null,
    val lastAutoBackupPrunedCount: Int = 0,
    val preImportUndoCreatedAtMillis: Long = 0L,
    val recurringRemindersEnabled: Boolean = false,
    val autoRolloverBudgetsEnabled: Boolean = true,
    val rolledOverBudgetMonths: Set<String> = emptySet(),
    val lastUsedCategoryId: Long? = null,
    val lastUsedAccountId: Long? = null,
    val lastUsedPaymentMethod: String = "UPI",
    val lastSplitPersonIds: Set<Long> = emptySet(),
    val expenseDraft: ExpenseDraft = ExpenseDraft(),
    val recentSearches: List<String> = emptyList()
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val BALANCE_HIDDEN = booleanPreferencesKey("balance_hidden")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val AUTO_LOCK_DELAY = intPreferencesKey("auto_lock_delay_seconds")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val SCREEN_PRIVACY = booleanPreferencesKey("screen_privacy_enabled")
        val HIDE_NOTIFICATION_AMOUNTS = booleanPreferencesKey("hide_notification_amounts")
        val BUDGET_ALERTS_ENABLED = booleanPreferencesKey("budget_alerts_enabled")
        val MONTH_END_SUMMARY_ENABLED = booleanPreferencesKey("month_end_summary_enabled")
        val ALERTED_BUDGET_KEYS = stringSetPreferencesKey("alerted_budget_threshold_keys")
        val LAST_MONTH_SUMMARY_NOTIFIED = stringPreferencesKey("last_month_summary_notified")
        val WEEKLY_AUTO_BACKUP = booleanPreferencesKey("weekly_auto_backup_enabled")
        val AUTO_BACKUP_URI = stringPreferencesKey("auto_backup_folder_uri")
        val LAST_BACKUP_TS = longPreferencesKey("last_backup_timestamp")
        val LAST_VERIFIED_BACKUP_TS = longPreferencesKey("last_verified_backup_timestamp")
        val HAS_PENDING_BACKUP_CHANGES = booleanPreferencesKey("has_pending_backup_changes")
        val LAST_AUTO_BACKUP_STATUS = stringPreferencesKey("last_auto_backup_status")
        val LAST_AUTO_BACKUP_ERROR = stringPreferencesKey("last_auto_backup_error")
        val LAST_AUTO_BACKUP_PRUNED = intPreferencesKey("last_auto_backup_pruned_count")
        val PRE_IMPORT_UNDO_CREATED_AT = longPreferencesKey("pre_import_undo_created_at")
        val RECURRING_REMINDERS = booleanPreferencesKey("recurring_reminders_enabled")
        val AUTO_ROLLOVER_BUDGETS = booleanPreferencesKey("auto_rollover_budgets_enabled")
        val ROLLED_OVER_MONTHS = stringSetPreferencesKey("rolled_over_budget_months")
        val LAST_USED_CATEGORY_ID = longPreferencesKey("last_used_category_id")
        val LAST_USED_ACCOUNT_ID = longPreferencesKey("last_used_account_id")
        val LAST_USED_PAYMENT_METHOD = stringPreferencesKey("last_used_payment_method")
        val LAST_SPLIT_PERSON_IDS = stringSetPreferencesKey("last_split_person_ids")
        val DRAFT_AMOUNT = stringPreferencesKey("draft_expense_amount")
        val DRAFT_NOTE = stringPreferencesKey("draft_expense_note")
        val DRAFT_CATEGORY_ID = longPreferencesKey("draft_expense_category_id")
        val DRAFT_ACCOUNT_ID = longPreferencesKey("draft_expense_account_id")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches_csv")
    }

    val preferencesFlow: Flow<AppPreferences> = context.rupeeLedgerDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.name
        val themeMode = runCatching { AppThemeMode.valueOf(themeStr) }.getOrDefault(AppThemeMode.SYSTEM)
        val backupStatusStr = prefs[Keys.LAST_AUTO_BACKUP_STATUS] ?: AutoBackupRunStatus.NEVER.name
        val backupStatus = runCatching { AutoBackupRunStatus.valueOf(backupStatusStr) }
            .getOrDefault(AutoBackupRunStatus.NEVER)
        val splitIds = (prefs[Keys.LAST_SPLIT_PERSON_IDS] ?: emptySet())
            .mapNotNull { it.toLongOrNull() }
            .toSet()
        val recentList = (prefs[Keys.RECENT_SEARCHES] ?: "")
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        AppPreferences(
            themeMode = themeMode,
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: false,
            balanceHidden = prefs[Keys.BALANCE_HIDDEN] ?: false,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            displayName = prefs[Keys.DISPLAY_NAME] ?: "",
            autoLockDelaySeconds = prefs[Keys.AUTO_LOCK_DELAY] ?: 30,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            screenPrivacyEnabled = prefs[Keys.SCREEN_PRIVACY] ?: !BuildConfig.DEBUG,
            hideNotificationAmounts = prefs[Keys.HIDE_NOTIFICATION_AMOUNTS] ?: true,
            budgetAlertsEnabled = prefs[Keys.BUDGET_ALERTS_ENABLED] ?: true,
            monthEndSummaryEnabled = prefs[Keys.MONTH_END_SUMMARY_ENABLED] ?: true,
            alertedBudgetThresholdKeys = prefs[Keys.ALERTED_BUDGET_KEYS] ?: emptySet(),
            lastMonthSummaryNotified = prefs[Keys.LAST_MONTH_SUMMARY_NOTIFIED] ?: "",
            weeklyAutoBackupEnabled = prefs[Keys.WEEKLY_AUTO_BACKUP] ?: false,
            autoBackupFolderUri = prefs[Keys.AUTO_BACKUP_URI],
            lastBackupTimestampMillis = prefs[Keys.LAST_BACKUP_TS] ?: 0L,
            lastVerifiedBackupTimestampMillis = prefs[Keys.LAST_VERIFIED_BACKUP_TS] ?: 0L,
            hasPendingBackupChanges = prefs[Keys.HAS_PENDING_BACKUP_CHANGES] ?: false,
            lastAutoBackupStatus = backupStatus,
            lastAutoBackupError = prefs[Keys.LAST_AUTO_BACKUP_ERROR],
            lastAutoBackupPrunedCount = prefs[Keys.LAST_AUTO_BACKUP_PRUNED] ?: 0,
            preImportUndoCreatedAtMillis = prefs[Keys.PRE_IMPORT_UNDO_CREATED_AT] ?: 0L,
            recurringRemindersEnabled = prefs[Keys.RECURRING_REMINDERS] ?: false,
            autoRolloverBudgetsEnabled = prefs[Keys.AUTO_ROLLOVER_BUDGETS] ?: true,
            rolledOverBudgetMonths = prefs[Keys.ROLLED_OVER_MONTHS] ?: emptySet(),
            lastUsedCategoryId = prefs[Keys.LAST_USED_CATEGORY_ID]?.takeIf { it > 0L },
            lastUsedAccountId = prefs[Keys.LAST_USED_ACCOUNT_ID]?.takeIf { it > 0L },
            lastUsedPaymentMethod = prefs[Keys.LAST_USED_PAYMENT_METHOD] ?: "UPI",
            lastSplitPersonIds = splitIds,
            expenseDraft = ExpenseDraft(
                amountInput = prefs[Keys.DRAFT_AMOUNT] ?: "",
                note = prefs[Keys.DRAFT_NOTE] ?: "",
                categoryId = prefs[Keys.DRAFT_CATEGORY_ID]?.takeIf { it > 0L },
                accountId = prefs[Keys.DRAFT_ACCOUNT_ID]?.takeIf { it > 0L }
            ),
            recentSearches = recentList
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.rupeeLedgerDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setBalanceHidden(hidden: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.BALANCE_HIDDEN] = hidden }
    }

    suspend fun setOnboardingCompleted(completed: Boolean, displayName: String? = null) {
        context.rupeeLedgerDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = completed
            if (displayName != null) {
                prefs[Keys.DISPLAY_NAME] = displayName.trim().take(40)
            }
        }
    }

    suspend fun setDisplayName(displayName: String) {
        context.rupeeLedgerDataStore.edit { it[Keys.DISPLAY_NAME] = displayName.trim().take(40) }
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

    suspend fun setHideNotificationAmounts(enabled: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.HIDE_NOTIFICATION_AMOUNTS] = enabled }
    }

    suspend fun setBudgetAlertsEnabled(enabled: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.BUDGET_ALERTS_ENABLED] = enabled }
    }

    suspend fun setMonthEndSummaryEnabled(enabled: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.MONTH_END_SUMMARY_ENABLED] = enabled }
    }

    suspend fun markBudgetThresholdAlerted(key: String) {
        context.rupeeLedgerDataStore.edit { prefs ->
            val current = prefs[Keys.ALERTED_BUDGET_KEYS] ?: emptySet()
            prefs[Keys.ALERTED_BUDGET_KEYS] = (current + key).toList().takeLast(48).toSet()
        }
    }

    suspend fun markMonthEndSummaryNotified(yearMonthKey: String) {
        context.rupeeLedgerDataStore.edit { it[Keys.LAST_MONTH_SUMMARY_NOTIFIED] = yearMonthKey }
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

    suspend fun markPendingBackupChanges(hasPending: Boolean) {
        context.rupeeLedgerDataStore.edit { it[Keys.HAS_PENDING_BACKUP_CHANGES] = hasPending }
    }

    suspend fun recordPreImportUndoCreated(createdAtMillis: Long) {
        context.rupeeLedgerDataStore.edit { it[Keys.PRE_IMPORT_UNDO_CREATED_AT] = createdAtMillis }
    }

    suspend fun clearPreImportUndo() {
        context.rupeeLedgerDataStore.edit { it.remove(Keys.PRE_IMPORT_UNDO_CREATED_AT) }
    }

    suspend fun recordAutoBackupResult(
        timestampMillis: Long,
        status: AutoBackupRunStatus,
        errorMessage: String? = null,
        prunedCount: Int = 0,
        verified: Boolean = false
    ) {
        context.rupeeLedgerDataStore.edit { prefs ->
            if (status == AutoBackupRunStatus.SUCCESS && verified) {
                prefs[Keys.LAST_BACKUP_TS] = timestampMillis
                prefs[Keys.LAST_VERIFIED_BACKUP_TS] = timestampMillis
                prefs[Keys.HAS_PENDING_BACKUP_CHANGES] = false
            }
            prefs[Keys.LAST_AUTO_BACKUP_STATUS] = status.name
            if (errorMessage.isNullOrBlank()) {
                prefs.remove(Keys.LAST_AUTO_BACKUP_ERROR)
            } else {
                prefs[Keys.LAST_AUTO_BACKUP_ERROR] = errorMessage.take(240)
            }
            prefs[Keys.LAST_AUTO_BACKUP_PRUNED] = prunedCount.coerceAtLeast(0)
        }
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

    suspend fun recordSmartExpenseDefaults(
        categoryId: Long?,
        accountId: Long?,
        paymentMethod: String,
        splitPersonIds: Set<Long>? = null
    ) {
        context.rupeeLedgerDataStore.edit { prefs ->
            if (categoryId != null && categoryId > 0L) prefs[Keys.LAST_USED_CATEGORY_ID] = categoryId
            if (accountId != null && accountId > 0L) prefs[Keys.LAST_USED_ACCOUNT_ID] = accountId
            prefs[Keys.LAST_USED_PAYMENT_METHOD] = paymentMethod
            if (splitPersonIds != null && splitPersonIds.isNotEmpty()) {
                prefs[Keys.LAST_SPLIT_PERSON_IDS] = splitPersonIds.map { it.toString() }.toSet()
            }
        }
    }

    suspend fun saveExpenseDraft(draft: ExpenseDraft) {
        context.rupeeLedgerDataStore.edit { prefs ->
            if (!draft.hasContent) {
                prefs.remove(Keys.DRAFT_AMOUNT)
                prefs.remove(Keys.DRAFT_NOTE)
                prefs.remove(Keys.DRAFT_CATEGORY_ID)
                prefs.remove(Keys.DRAFT_ACCOUNT_ID)
            } else {
                prefs[Keys.DRAFT_AMOUNT] = draft.amountInput
                prefs[Keys.DRAFT_NOTE] = draft.note.take(160)
                if (draft.categoryId != null && draft.categoryId > 0L) {
                    prefs[Keys.DRAFT_CATEGORY_ID] = draft.categoryId
                } else {
                    prefs.remove(Keys.DRAFT_CATEGORY_ID)
                }
                if (draft.accountId != null && draft.accountId > 0L) {
                    prefs[Keys.DRAFT_ACCOUNT_ID] = draft.accountId
                } else {
                    prefs.remove(Keys.DRAFT_ACCOUNT_ID)
                }
            }
        }
    }

    suspend fun clearExpenseDraft() {
        saveExpenseDraft(ExpenseDraft())
    }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim().take(60)
        if (clean.length < 2) return
        context.rupeeLedgerDataStore.edit { prefs ->
            val current = (prefs[Keys.RECENT_SEARCHES] ?: "")
                .split('\n')
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(clean, ignoreCase = true) }
            val updated = (listOf(clean) + current).take(8)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        context.rupeeLedgerDataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
    }
}
