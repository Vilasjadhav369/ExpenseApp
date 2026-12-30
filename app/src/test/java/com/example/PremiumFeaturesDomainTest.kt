package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupPayload
import com.example.backup.BackupValidationException
import com.example.backup.BackupValidator
import com.example.data.db.AccountEntity
import com.example.data.db.AccountTransferEntity
import com.example.data.db.AccountTypes
import com.example.data.db.CategoryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.RupeeLedgerDatabase
import com.example.data.db.SavingsGoalEntity
import com.example.data.db.TransactionEntity
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.AccountBalanceCalculator
import com.example.domain.BudgetCalculator
import com.example.domain.CalendarAggregator
import com.example.domain.CashFlowCalculator
import com.example.domain.CategoryInfo
import com.example.domain.DuplicateExpenseDetector
import com.example.domain.ExpenseSpendRecord
import com.example.domain.QuickAddParser
import com.example.domain.StreakCalculator
import com.example.domain.YearMonthKey
import com.example.security.PinManager
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeUiState
import com.example.ui.settings.DataHealthScreen
import com.example.ui.theme.RupeeLedgerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

class PremiumFeaturesDomainTest {

    private val istZone: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    private val sampleCategories = listOf(
        CategoryInfo(1L, "Food", "food", 0xFF0B6E4FL),
        CategoryInfo(2L, "Transport", "transport", 0xFF3E6B89L),
        CategoryInfo(3L, "Shopping", "shopping", 0xFF8A5A70L)
    )

    private val sampleAccounts = listOf(
        AccountEntity(id = 1L, name = "UPI / Bank", type = AccountTypes.UPI_BANK, openingBalancePaise = 1_000_000L, isDefault = true, sortOrder = 0),
        AccountEntity(id = 2L, name = "Cash", type = AccountTypes.CASH, openingBalancePaise = 200_000L, sortOrder = 1),
        AccountEntity(id = 3L, name = "Card", type = AccountTypes.CARD, openingBalancePaise = 0L, sortOrder = 2)
    )

    @Test
    fun `QuickAddParser parses amount, note, category, and payment account`() {
        val r1 = QuickAddParser.parse("200 chai", sampleCategories, sampleAccounts)
        assertEquals(20_000L, r1.amountPaise)
        assertEquals("chai", r1.note)
        assertEquals(1L, r1.suggestedCategoryId)

        val r2 = QuickAddParser.parse("450 uber cash", sampleCategories, sampleAccounts)
        assertEquals(45_000L, r2.amountPaise)
        assertEquals("uber", r2.note)
        assertEquals(2L, r2.suggestedCategoryId)
        assertEquals(2L, r2.suggestedAccountId)
        assertEquals("Cash", r2.suggestedPaymentMethod)

        val r3 = QuickAddParser.parse("₹120.50 coffee card", sampleCategories, sampleAccounts)
        assertEquals(12_050L, r3.amountPaise)
        assertEquals("coffee", r3.note)
        assertEquals(3L, r3.suggestedAccountId)
        assertEquals("Card", r3.suggestedPaymentMethod)

        val r4 = QuickAddParser.parse("lunch 180 upi", sampleCategories, sampleAccounts)
        assertEquals(18_000L, r4.amountPaise)
        assertEquals("lunch", r4.note)
        assertEquals(1L, r4.suggestedAccountId)
        assertEquals("UPI", r4.suggestedPaymentMethod)
    }

    @Test
    fun `AccountBalanceCalculator handles inflows, outflows, friend-paid splits, and neutral transfers`() {
        val txs = listOf(
            // My UPI expense: -25,000 paise from UPI
            TransactionEntity(id = 1L, totalAmountPaise = 25_000L, mySharePaise = 25_000L, categoryId = 1L, timestampMillis = 1000L, paymentMethod = "UPI", accountId = 1L),
            // Friend-paid shared bill: 0 leaves my wallets!
            TransactionEntity(id = 2L, totalAmountPaise = 100_000L, mySharePaise = 50_000L, categoryId = 1L, timestampMillis = 2000L, paymentMethod = "UPI", isShared = true, paidByPersonId = 9L, accountId = 1L)
        )
        val inflows = listOf(
            MoneyReceivedEntity(id = 1L, amountPaise = 50_000L, source = "SALARY", paymentMethod = "Cash", timestampMillis = 1500L, accountId = 2L)
        )
        val transfers = listOf(
            AccountTransferEntity(id = 1L, fromAccountId = 1L, toAccountId = 2L, amountPaise = 100_000L, timestampMillis = 1800L, note = "ATM")
        )

        val beforeTransfer = AccountBalanceCalculator.calculateBalances(sampleAccounts, txs, inflows, emptyList())
        val afterTransfer = AccountBalanceCalculator.calculateBalances(sampleAccounts, txs, inflows, transfers)

        // Net balance across all wallets must be unchanged by an internal transfer
        assertEquals(
            AccountBalanceCalculator.totalNetBalancePaise(beforeTransfer),
            AccountBalanceCalculator.totalNetBalancePaise(afterTransfer)
        )

        val upi = afterTransfer.first { it.account.id == 1L }
        val cash = afterTransfer.first { it.account.id == 2L }
        assertEquals(1_000_000L - 25_000L - 100_000L, upi.currentBalancePaise)
        assertEquals(200_000L + 50_000L + 100_000L, cash.currentBalancePaise)
    }

    @Test
    fun `StreakCalculator computes zero-spend days, streaks, and savings rate`() {
        val month = YearMonthKey(2026, 12)
        fun istMillis(day: Int): Long = Calendar.getInstance(istZone).apply {
            clear()
            set(2026, Calendar.DECEMBER, day, 12, 0, 0)
        }.timeInMillis

        // Spent only on day 1 and day 3; today is day 6 => zero-spend days: 2, 4, 5, 6 (4 days), current streak: 3, best: 3
        val txs = listOf(
            ExpenseSpendRecord(1L, 10_000L, 10_000L, 1L, istMillis(1), false),
            ExpenseSpendRecord(2L, 20_000L, 20_000L, 1L, istMillis(3), false)
        )
        val result = StreakCalculator.calculate(
            yearMonth = month,
            transactions = txs,
            totalReceivedPaise = 100_000L,
            totalSpentPaise = 30_000L,
            nowMillis = istMillis(6),
            timeZone = istZone
        )
        assertEquals(6, result.elapsedDaysInMonth)
        assertEquals(4, result.zeroSpendDaysInMonth)
        assertEquals(3, result.currentZeroSpendStreakDays)
        assertEquals(3, result.bestZeroSpendStreakInMonth)
        assertEquals(70_000L, result.savedPaise)
        assertEquals(70, result.savingsRatePercent)
    }

    @Test
    fun `CalendarAggregator groups daily totals within target month`() {
        val month = YearMonthKey(2026, 12)
        fun millis(monthIndex: Int, day: Int): Long = Calendar.getInstance(istZone).apply {
            clear()
            set(2026, monthIndex, day, 10, 0, 0)
        }.timeInMillis

        val txs = listOf(
            ExpenseSpendRecord(1L, 12_000L, 12_000L, 1L, millis(Calendar.DECEMBER, 5), false),
            ExpenseSpendRecord(2L, 8_000L, 8_000L, 1L, millis(Calendar.DECEMBER, 5), false),
            ExpenseSpendRecord(3L, 50_000L, 50_000L, 1L, millis(Calendar.DECEMBER, 10), false),
            ExpenseSpendRecord(4L, 99_000L, 99_000L, 1L, millis(Calendar.NOVEMBER, 30), false)
        )
        val grid = CalendarAggregator.aggregateMonth(month, txs, istZone)
        assertEquals(20_000L, grid.dayTotals[5]?.totalSpentPaise)
        assertEquals(2, grid.dayTotals[5]?.expenseCount)
        assertEquals(50_000L, grid.dayTotals[10]?.totalSpentPaise)
        assertEquals(70_000L, grid.monthTotalPaise)
        assertEquals(50_000L, grid.maxDaySpendPaise)
        assertTrue(CalendarAggregator.isSameLocalDay(millis(Calendar.DECEMBER, 5), month, 5, istZone))
    }

    @Test
    fun `DuplicateExpenseDetector flags only same amount and category within 60s`() {
        val now = 1_700_000_000_000L
        val existing = listOf(
            TransactionEntity(id = 1L, totalAmountPaise = 20_000L, mySharePaise = 20_000L, categoryId = 1L, timestampMillis = now - 30_000L)
        )
        assertNotNull(DuplicateExpenseDetector.findRecentDuplicate(20_000L, 1L, now, existing))
        assertNull(DuplicateExpenseDetector.findRecentDuplicate(20_000L, 1L, now + 60_000L, existing))
        assertNull(DuplicateExpenseDetector.findRecentDuplicate(20_000L, 2L, now, existing))
    }

    @Test
    fun `BackupValidator accepts v3 wallets and rejects dangling transfer account FK`() {
        val validV3 = BackupPayload(
            schemaVersion = 3,
            exportedAtMillis = 1_760_000_000_000L,
            categories = listOf(CategoryEntity(id = 1L, name = "Food", iconKey = "food", colorArgb = 1L)),
            people = emptyList(),
            transactions = emptyList(),
            splits = emptyList(),
            ledgerEntries = emptyList(),
            budgets = emptyList(),
            accounts = listOf(
                AccountEntity(id = 1L, name = "UPI", type = AccountTypes.UPI_BANK),
                AccountEntity(id = 2L, name = "Cash", type = AccountTypes.CASH)
            ),
            accountTransfers = listOf(
                AccountTransferEntity(id = 1L, fromAccountId = 1L, toAccountId = 2L, amountPaise = 50_000L, timestampMillis = 1000L)
            ),
            savingsGoals = listOf(
                SavingsGoalEntity(id = 1L, title = "Emergency", targetPaise = 5_000_000L, savedPaise = 1_000_000L)
            )
        )
        val summary = BackupValidator.validateAndSummarize(validV3)
        assertEquals(2, summary.accountCount)
        assertEquals(1, summary.transferCount)
        assertEquals(1, summary.savingsGoalCount)

        val invalidTransfer = validV3.copy(
            accountTransfers = listOf(
                AccountTransferEntity(id = 1L, fromAccountId = 1L, toAccountId = 999L, amountPaise = 50_000L, timestampMillis = 1000L)
            )
        )
        var threw = false
        try {
            BackupValidator.validateAndSummarize(invalidTransfer)
        } catch (_: BackupValidationException) {
            threw = true
        }
        assertTrue("Expected BackupValidationException for missing destination wallet", threw)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class PremiumUiRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `HomeScreen toggles balance visibility using eye icon`() {
        val month = YearMonthKey(2026, 12)
        val summary = BudgetCalculator.calculateMonthlySummary(month, emptyList(), emptyList(), emptyList())
        val cashFlow = CashFlowCalculator.calculateMonthlyCashFlow(month, emptyList(), emptyList())
        var toggled = false

        composeRule.setContent {
            RupeeLedgerTheme {
                HomeScreen(
                    state = HomeUiState(
                        isLoading = false,
                        currentMonth = month,
                        selectedMonth = month,
                        monthlySummary = summary,
                        cashFlow = cashFlow,
                        balanceHidden = false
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
                    onOpenSettings = {},
                    onToggleBalanceHidden = { toggled = true }
                )
            }
        }

        composeRule.onNodeWithTag("home_toggle_balance_visibility").performClick()
        assertTrue(toggled)
    }

    @Test
    fun `DataHealthScreen clearly discloses unencrypted Room storage`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = RupeeLedgerDatabase.createInMemory(context)
        try {
            val repo = LedgerRepository(db)
            val prefs = PreferencesRepository(context)
            val pinManager = PinManager(object : com.example.security.SecretStore {
                private val strings = mutableMapOf<String, String>()
                private val ints = mutableMapOf<String, Int>()
                private val longs = mutableMapOf<String, Long>()
                override fun getString(key: String): String? = strings[key]
                override fun putString(key: String, value: String) { strings[key] = value }
                override fun getInt(key: String, defaultValue: Int): Int = ints[key] ?: defaultValue
                override fun putInt(key: String, value: Int) { ints[key] = value }
                override fun getLong(key: String, defaultValue: Long): Long = longs[key] ?: defaultValue
                override fun putLong(key: String, value: Long) { longs[key] = value }
                override fun remove(key: String) {
                    strings.remove(key); ints.remove(key); longs.remove(key)
                }
            })
            composeRule.setContent {
                RupeeLedgerTheme {
                    DataHealthScreen(
                        repository = repo,
                        preferencesRepository = prefs,
                        pinManager = pinManager,
                        onBack = {},
                        onOpenSettingsBackup = {}
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Data Health").assertIsDisplayed()
            composeRule.onNodeWithText("unencrypted", substring = true, ignoreCase = true).assertIsDisplayed()
        } finally {
            db.close()
        }
    }
}
