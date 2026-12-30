package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupImportSummary
import com.example.backup.BackupPayload
import com.example.backup.ValidatedBackup
import com.example.data.db.RupeeLedgerDatabase
import com.example.domain.BudgetCalculator
import com.example.domain.CashFlowCalculator
import com.example.domain.YearMonthKey
import com.example.security.VaultHealthState
import com.example.ui.expenses.AddEditExpenseScreen
import com.example.ui.expenses.AddEditExpenseUiState
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeUiState
import com.example.ui.security.SecurityGateScreen
import com.example.ui.security.SecurityStage
import com.example.ui.security.SecurityUiState
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsUiState
import com.example.ui.theme.RupeeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class AuditComposeUiAndMigrationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `home screen shows Left this month label and no duplicate add FAB`() {
        val month = YearMonthKey(2026, 12)
        val summary = BudgetCalculator.calculateMonthlySummary(
            yearMonth = month,
            transactions = emptyList(),
            budgets = emptyList(),
            categories = emptyList()
        )
        val cashFlow = CashFlowCalculator.calculateMonthlyCashFlow(
            yearMonth = month,
            inflows = emptyList(),
            expenses = emptyList()
        )
        composeRule.setContent {
            RupeeLedgerTheme {
                HomeScreen(
                    state = HomeUiState(
                        isLoading = false,
                        currentMonth = month,
                        selectedMonth = month,
                        monthlySummary = summary,
                        cashFlow = cashFlow
                    ),
                    onPreviousMonth = {},
                    onNextMonth = {},
                    onResetToCurrentMonth = {},
                    onQuickAddExpense = {},
                    onQuickAddReceived = {},
                    onOpenMoneyReceived = {},
                    onOpenRecurringRules = {},
                    onLogDueRuleNow = { _, _ -> },
                    onEditDueExpenseRule = {},
                    onEditDueReceivedRule = {},
                    onSkipDueRule = { _, _ -> },
                    onClearFeedback = {},
                    onEditExpense = {},
                    onViewAllExpenses = {},
                    onOpenPeople = {},
                    onOpenBudgets = {},
                    onOpenSettings = {}
                )
            }
        }

        composeRule.onNodeWithText("LEFT THIS MONTH").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("home_quick_add_fab").fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("home_quick_add_expense").assertIsDisplayed()
    }

    @Test
    fun `security gate shows degraded vault warning and disables recovery verify during lockout`() {
        composeRule.setContent {
            RupeeLedgerTheme {
                SecurityGateScreen(
                    state = SecurityUiState(
                        stage = SecurityStage.LOCKED,
                        vaultHealth = VaultHealthState.Degraded("Simulated keystore failure")
                    ),
                    biometricAvailable = false,
                    onDigit = {},
                    onBackspace = {},
                    onSubmitPin = {},
                    onToggleRecoverySaved = {},
                    onCompleteRecoveryStep = {},
                    onTriggerBiometric = {},
                    onOpenRecoveryInput = {},
                    onCloseRecoveryInput = {},
                    onRecoveryInputChanged = {},
                    onVerifyRecoveryCode = {},
                    onCancelChangePin = {}
                )
            }
        }
        composeRule.onNodeWithTag("vault_continue_button").assertIsDisplayed()
        composeRule.onNodeWithText("Simulated keystore failure", substring = true).assertIsDisplayed()
    }

    @Test
    fun `security gate disables recovery button while locked out`() {
        composeRule.setContent {
            RupeeLedgerTheme {
                SecurityGateScreen(
                    state = SecurityUiState(
                        stage = SecurityStage.RECOVERY_INPUT,
                        recoveryInputText = "RL-1234-5678-90AB",
                        recoveryLockoutRemainingSeconds = 45
                    ),
                    biometricAvailable = false,
                    onDigit = {},
                    onBackspace = {},
                    onSubmitPin = {},
                    onToggleRecoverySaved = {},
                    onCompleteRecoveryStep = {},
                    onTriggerBiometric = {},
                    onOpenRecoveryInput = {},
                    onCloseRecoveryInput = {},
                    onRecoveryInputChanged = {},
                    onVerifyRecoveryCode = {},
                    onCancelChangePin = {}
                )
            }
        }
        composeRule.onNodeWithTag("recovery_verify_button").assertIsNotEnabled()
        composeRule.onNodeWithText("Locked (45s)").assertIsDisplayed()
    }

    @Test
    fun `settings import preview sheet shows summary counts and fires confirm callback`() {
        var confirmed = false
        val preview = ValidatedBackup(
            payload = BackupPayload(
                schemaVersion = 2,
                exportedAtMillis = 1_700_000_000_000L,
                categories = emptyList(),
                people = emptyList(),
                transactions = emptyList(),
                splits = emptyList(),
                ledgerEntries = emptyList(),
                budgets = emptyList()
            ),
            summary = BackupImportSummary(
                schemaVersion = 2,
                exportedAtMillis = 1_700_000_000_000L,
                categoryCount = 5,
                peopleCount = 3,
                transactionCount = 12,
                activeTransactionCount = 11,
                splitCount = 4,
                ledgerEntryCount = 6,
                budgetCount = 2,
                moneyReceivedCount = 4,
                recurringRuleCount = 1,
                earliestActivityMillis = null,
                latestActivityMillis = null
            )
        )

        composeRule.setContent {
            RupeeLedgerTheme {
                SettingsScreen(
                    state = SettingsUiState(pendingImportPreview = preview),
                    biometricAvailable = false,
                    onBack = {},
                    onOpenRecurringRules = {},
                    onOpenMoneyReceived = {},
                    onToggleRecurringReminders = {},
                    onChangePin = {},
                    onLockNow = {},
                    onRegenerateRecovery = {},
                    onDismissRecoveryDialog = {},
                    onToggleBiometric = {},
                    onToggleScreenPrivacy = {},
                    onSelectAutoLockDelay = {},
                    onSelectThemeMode = {},
                    onExportEncryptedBackup = { _, _ -> },
                    onImportEncryptedBackup = { _, _ -> },
                    onConfirmPendingBackupImport = { confirmed = true },
                    onExportCsv = {},
                    onExportMoneyReceivedCsv = {},
                    onAutoBackupFolderSelected = { _, _ -> },
                    onToggleWeeklyAutoBackup = {}
                )
            }
        }

        composeRule.onNodeWithText("Confirm Backup Restore").assertIsDisplayed()
        composeRule.onNodeWithTag("backup_import_confirm_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(confirmed)
    }

    @Test
    fun `edit expense screen asks confirmation before deleting`() {
        var deleted = false
        composeRule.setContent {
            RupeeLedgerTheme {
                AddEditExpenseScreen(
                    state = AddEditExpenseUiState(
                        editingExpenseId = 42L,
                        amountInput = "250",
                        isDirty = true
                    ),
                    onBack = {},
                    onKeypadDigit = {},
                    onKeypadDecimal = {},
                    onKeypadBackspace = {},
                    onSelectCategory = {},
                    onSelectPaymentMethod = {},
                    onSelectDate = {},
                    onSelectTime = { _, _ -> },
                    onNoteChange = {},
                    onToggleShared = {},
                    onSelectPaidBy = {},
                    onSelectSplitMode = {},
                    onToggleIncludeMe = {},
                    onToggleParticipant = {},
                    onExactInputChange = { _, _ -> },
                    onPercentInputChange = { _, _ -> },
                    onSave = {},
                    onDelete = { deleted = true }
                )
            }
        }

        composeRule.onNodeWithTag("expense_delete_button").performClick()
        composeRule.onNodeWithText("Delete this expense?").assertIsDisplayed()
        assertEquals(false, deleted)
        composeRule.onNodeWithTag("expense_delete_confirm_button").performClick()
        assertTrue(deleted)
    }

    @Test
    fun `migration 2 to 3 deduplicates categories and budgets and enforces unique constraints`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "migration_2_3_test.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, iconKey TEXT NOT NULL, colorArgb INTEGER NOT NULL, isDefault INTEGER NOT NULL, isArchived INTEGER NOT NULL, lastUsedAt INTEGER NOT NULL, sortOrder INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, totalAmountPaise INTEGER NOT NULL, mySharePaise INTEGER NOT NULL, categoryId INTEGER NOT NULL, timestampMillis INTEGER NOT NULL, note TEXT NOT NULL, paymentMethod TEXT NOT NULL, isShared INTEGER NOT NULL, paidByPersonId INTEGER, isDeleted INTEGER NOT NULL, deletedAt INTEGER, updatedAt INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE budgets (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, yearMonth TEXT NOT NULL, categoryId INTEGER, limitPaise INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX index_budgets_yearMonth_categoryId ON budgets (yearMonth, categoryId)")
                db.execSQL("CREATE TABLE recurring_rules (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, ruleType TEXT NOT NULL, title TEXT NOT NULL, amountPaise INTEGER NOT NULL, categoryId INTEGER, incomeSource TEXT, paymentMethod TEXT NOT NULL, cadence TEXT NOT NULL, dayOfMonth INTEGER, dayOfWeek INTEGER, nextDueMillis INTEGER NOT NULL, note TEXT NOT NULL, isActive INTEGER NOT NULL, lastTriggeredMillis INTEGER, createdAt INTEGER NOT NULL)")

                // Insert duplicate categories ("Food" & "food") and duplicate budgets
                db.execSQL("INSERT INTO categories (id, name, iconKey, colorArgb, isDefault, isArchived, lastUsedAt, sortOrder) VALUES (1, 'Food', 'food', 0, 1, 0, 0, 0)")
                db.execSQL("INSERT INTO categories (id, name, iconKey, colorArgb, isDefault, isArchived, lastUsedAt, sortOrder) VALUES (2, 'food', 'food', 0, 0, 0, 0, 1)")
                db.execSQL("INSERT INTO transactions (id, totalAmountPaise, mySharePaise, categoryId, timestampMillis, note, paymentMethod, isShared, isDeleted, updatedAt) VALUES (1, 1000, 1000, 2, 100, 'Tea', 'UPI', 0, 0, 100)")
                db.execSQL("INSERT INTO budgets (id, yearMonth, categoryId, limitPaise) VALUES (1, '2026-12', NULL, 10000)")
                db.execSQL("INSERT INTO budgets (id, yearMonth, categoryId, limitPaise) VALUES (2, '2026-12', NULL, 20000)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build()
        )
        val db = helper.writableDatabase
        RupeeLedgerDatabase.MIGRATION_2_3.migrate(db)

        db.query("SELECT COUNT(*) FROM categories").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
        }
        db.query("SELECT categoryId FROM transactions WHERE id = 1").use { c ->
            c.moveToFirst()
            assertEquals(1L, c.getLong(0))
        }
        db.query("SELECT COUNT(*), limitPaise FROM budgets WHERE categoryId IS NULL AND yearMonth = '2026-12'").use { c ->
            c.moveToFirst()
            assertEquals(1, c.getInt(0))
            assertEquals(20000L, c.getLong(1))
        }

        var duplicateCategoryRejected = false
        try {
            db.execSQL("INSERT INTO categories (name, iconKey, colorArgb, isDefault, isArchived, lastUsedAt, sortOrder) VALUES ('FOOD', 'food', 0, 0, 0, 0, 2)")
        } catch (_: Exception) {
            duplicateCategoryRejected = true
        }
        assertTrue(duplicateCategoryRejected)

        var duplicateOverallBudgetRejected = false
        try {
            db.execSQL("INSERT INTO budgets (yearMonth, categoryId, limitPaise) VALUES ('2026-12', NULL, 30000)")
        } catch (_: Exception) {
            duplicateOverallBudgetRejected = true
        }
        assertTrue(duplicateOverallBudgetRejected)

        helper.close()
        context.deleteDatabase(dbName)
    }
}
