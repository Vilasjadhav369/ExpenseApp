package com.example.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.AccountEntity
import com.example.data.db.AccountTransferEntity
import com.example.data.db.BudgetEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.LedgerEntryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.PersonWithBalance
import com.example.data.db.RecurringRuleEntity
import com.example.data.db.TransactionWithCategory
import com.example.data.repository.AutoBackupRunStatus
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.AccountBalanceCalculator
import com.example.domain.AccountBalanceSummary
import com.example.domain.AnalyticsExpenseRecord
import com.example.domain.BudgetCalculator
import com.example.domain.BudgetTargetRecord
import com.example.domain.CashFlowCalculator
import com.example.domain.CategoryInfo
import com.example.domain.DueStatus
import com.example.domain.ExpenseSpendRecord
import com.example.domain.LedgerService
import com.example.domain.MoneyReceivedRecord
import com.example.domain.MoneyReceivedSource
import com.example.domain.MonthInsightsSummary
import com.example.domain.MonthlyBudgetSummary
import com.example.domain.MonthlyCashFlowSummary
import com.example.domain.NetLedgerSummary
import com.example.domain.QuickExpenseTemplate
import com.example.domain.QuickRepeatEngine
import com.example.domain.RecurringRuleType
import com.example.domain.RecurringScheduleEngine
import com.example.domain.SpendAnalyticsEngine
import com.example.domain.StreakAndSavingsSummary
import com.example.domain.StreakCalculator
import com.example.domain.YearMonthKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeDueRule(
    val entity: RecurringRuleEntity,
    val ruleType: RecurringRuleType,
    val dueStatus: DueStatus
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val currentMonth: YearMonthKey = YearMonthKey.now(),
    val selectedMonth: YearMonthKey = YearMonthKey.now(),
    val isCurrentMonth: Boolean = true,
    val canGoNextMonth: Boolean = false,
    val monthlySummary: MonthlyBudgetSummary? = null,
    val cashFlow: MonthlyCashFlowSummary? = null,
    val insights: MonthInsightsSummary? = null,
    val streakSummary: StreakAndSavingsSummary? = null,
    val todaySpentPaise: Long = 0L,
    val todayExpenseCount: Int = 0,
    val balanceHidden: Boolean = false,
    val displayName: String = "",
    val walletSummaries: List<AccountBalanceSummary> = emptyList(),
    val totalWalletBalancePaise: Long = 0L,
    val quickTemplates: List<QuickExpenseTemplate> = emptyList(),
    val lastExpenseId: Long? = null,
    val recentTransactions: List<TransactionWithCategory> = emptyList(),
    val peopleSummary: NetLedgerSummary = NetLedgerSummary(0L, 0L, 0L),
    val dueRecurringRules: List<HomeDueRule> = emptyList(),
    val activeRecurringCount: Int = 0,
    val nextUpcomingRule: HomeDueRule? = null,
    val weeklyAutoBackupEnabled: Boolean = false,
    val autoBackupStatus: AutoBackupRunStatus = AutoBackupRunStatus.NEVER,
    val lastVerifiedBackupAtMillis: Long = 0L,
    val hasPendingBackupChanges: Boolean = false,
    val feedbackMessage: String? = null
)

class HomeViewModel(
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository? = null
) : ViewModel() {

    private val selectedMonthFlow = MutableStateFlow(YearMonthKey.now())
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val localBalanceHiddenFlow = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            val prefsRepo = preferencesRepository ?: return@launch
            val prefs = prefsRepo.preferencesFlow.first()
            localBalanceHiddenFlow.value = prefs.balanceHidden
            val liveMonth = YearMonthKey.now()
            val monthKey = liveMonth.toStorageString()
            if (prefs.autoRolloverBudgetsEnabled && monthKey !in prefs.rolledOverBudgetMonths) {
                repository.copyBudgetsFromLatestPriorMonth(liveMonth, overwriteExisting = false)
                prefsRepo.markMonthRolledOver(monthKey)
            }
        }
    }

    private data class LedgerCoreData(
        val transactions: List<TransactionWithCategory>,
        val categories: List<CategoryEntity>,
        val budgets: List<BudgetEntity>,
        val people: List<PersonWithBalance>
    )

    private data class WalletCoreData(
        val accounts: List<AccountEntity>,
        val transfers: List<AccountTransferEntity>,
        val rawTransactions: List<com.example.data.db.TransactionEntity>,
        val inflows: List<MoneyReceivedEntity>,
        val ledgerEntries: List<LedgerEntryEntity>
    )

    private data class UiMetaData(
        val selectedMonth: YearMonthKey,
        val activeRules: List<RecurringRuleEntity>,
        val feedback: String?,
        val balanceHidden: Boolean,
        val displayName: String,
        val weeklyAutoBackupEnabled: Boolean,
        val autoBackupStatus: AutoBackupRunStatus,
        val lastVerifiedBackupAtMillis: Long,
        val hasPendingBackupChanges: Boolean
    )

    private val ledgerCoreFlow = combine(
        repository.observeActiveTransactionsWithCategory(),
        repository.observeAllCategories(),
        repository.observeAllBudgets(),
        repository.observeActivePeopleWithBalances()
    ) { transactions, categories, budgets, people ->
        LedgerCoreData(transactions, categories, budgets, people)
    }

    private val walletCoreFlow = combine(
        repository.observeActiveAccounts(),
        repository.observeActiveTransfers(),
        repository.observeActiveTransactions(),
        repository.observeActiveMoneyReceived(),
        repository.observeAllActiveLedgerEntries()
    ) { accounts, transfers, rawTx, inflows, ledgerEntries ->
        WalletCoreData(accounts, transfers, rawTx, inflows, ledgerEntries)
    }

    private val prefsFlow = preferencesRepository?.preferencesFlow ?: flowOf(null)

    private val metaFlow = combine(
        selectedMonthFlow,
        repository.observeActiveRecurringRules(),
        feedbackFlow,
        prefsFlow,
        localBalanceHiddenFlow
    ) { selectedMonth, activeRules, feedback, prefs, localHidden ->
        UiMetaData(
            selectedMonth = selectedMonth,
            activeRules = activeRules,
            feedback = feedback,
            balanceHidden = prefs?.balanceHidden ?: localHidden,
            displayName = prefs?.displayName.orEmpty(),
            weeklyAutoBackupEnabled = prefs?.weeklyAutoBackupEnabled ?: false,
            autoBackupStatus = prefs?.lastAutoBackupStatus ?: AutoBackupRunStatus.NEVER,
            lastVerifiedBackupAtMillis = prefs?.lastVerifiedBackupTimestampMillis
                ?.takeIf { it > 0L } ?: (prefs?.lastBackupTimestampMillis ?: 0L),
            hasPendingBackupChanges = prefs?.hasPendingBackupChanges ?: false
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(
        ledgerCoreFlow,
        walletCoreFlow,
        metaFlow
    ) { core, wallets, meta ->
        val nowMillis = System.currentTimeMillis()
        val liveCurrentMonth = YearMonthKey.fromEpochMillis(nowMillis)
        val clampedMonth = if (meta.selectedMonth > liveCurrentMonth) liveCurrentMonth else meta.selectedMonth

        val spendRecords = core.transactions.map { tx ->
            ExpenseSpendRecord(
                id = tx.id,
                mySharePaise = tx.mySharePaise,
                totalAmountPaise = tx.totalAmountPaise,
                categoryId = tx.categoryId,
                timestampMillis = tx.timestampMillis,
                isDeleted = tx.isDeleted
            )
        }
        val analyticsRecords = core.transactions.map { tx ->
            AnalyticsExpenseRecord(
                id = tx.id,
                mySharePaise = tx.mySharePaise,
                totalAmountPaise = tx.totalAmountPaise,
                categoryId = tx.categoryId,
                categoryName = tx.categoryName,
                categoryIconKey = tx.categoryIconKey,
                categoryColorArgb = tx.categoryColorArgb,
                timestampMillis = tx.timestampMillis,
                note = tx.note,
                paymentMethod = tx.paymentMethod,
                isShared = tx.isShared,
                isDeleted = tx.isDeleted
            )
        }
        val catInfos = core.categories.map { c ->
            CategoryInfo(c.id, c.name, c.iconKey, c.colorArgb)
        }
        val budgetRecords = core.budgets.map { b ->
            BudgetTargetRecord(b.yearMonth, b.categoryId, b.limitPaise)
        }
        val inflowRecords = wallets.inflows.map { entry ->
            MoneyReceivedRecord(
                id = entry.id,
                amountPaise = entry.amountPaise,
                source = MoneyReceivedSource.fromStorage(entry.source),
                timestampMillis = entry.timestampMillis,
                isDeleted = entry.isDeleted
            )
        }

        val summary = BudgetCalculator.calculateMonthlySummary(
            yearMonth = clampedMonth,
            transactions = spendRecords,
            budgets = budgetRecords,
            categories = catInfos
        )

        val cashFlow = CashFlowCalculator.calculateMonthlyCashFlow(
            yearMonth = clampedMonth,
            inflows = inflowRecords,
            expenses = spendRecords
        )

        val insights = SpendAnalyticsEngine.calculateMonthInsights(
            yearMonth = clampedMonth,
            expenses = analyticsRecords,
            totalReceivedPaise = cashFlow.totalReceivedPaise,
            overallBudgetLimitPaise = summary.overallBudget.limitPaise,
            referenceNowMillis = nowMillis
        )

        val streakSummary = StreakCalculator.calculate(
            yearMonth = clampedMonth,
            transactions = spendRecords,
            totalReceivedPaise = cashFlow.totalReceivedPaise,
            totalSpentPaise = cashFlow.totalSpentPaise,
            nowMillis = nowMillis
        )

        val todayKey = StreakCalculator.dayKey(nowMillis)
        val todayTx = core.transactions.filter { StreakCalculator.dayKey(it.timestampMillis) == todayKey }
        val todaySpentPaise = todayTx.sumOf { it.mySharePaise }

        val walletSummaries = AccountBalanceCalculator.calculateBalances(
            accounts = wallets.accounts,
            transactions = wallets.rawTransactions,
            moneyReceived = wallets.inflows,
            transfers = wallets.transfers,
            ledgerEntries = wallets.ledgerEntries
        )
        val totalWalletBalance = AccountBalanceCalculator.totalNetBalancePaise(walletSummaries)

        val (monthStart, monthEndExcl) = BudgetCalculator.monthBoundsMillis(clampedMonth)
        val monthRecent = core.transactions
            .filter { tx -> tx.timestampMillis >= monthStart && tx.timestampMillis < monthEndExcl }
            .take(5)

        val peopleSummary = LedgerService.summarizeNetBalances(
            core.people.associate { it.id to it.balancePaise }
        )

        val evaluatedRules = meta.activeRules.map { rule ->
            HomeDueRule(
                entity = rule,
                ruleType = RecurringRuleType.fromStorage(rule.ruleType),
                dueStatus = RecurringScheduleEngine.evaluateDueStatus(rule.nextDueMillis, nowMillis)
            )
        }
        val dueRules = evaluatedRules.filter { it.dueStatus.isDue }
        val nextUpcoming = evaluatedRules.firstOrNull { !it.dueStatus.isDue }
        val quickTemplates = QuickRepeatEngine.buildTemplates(analyticsRecords, limit = 5)

        HomeUiState(
            isLoading = false,
            currentMonth = clampedMonth,
            selectedMonth = clampedMonth,
            isCurrentMonth = clampedMonth == liveCurrentMonth,
            canGoNextMonth = clampedMonth < liveCurrentMonth,
            monthlySummary = summary,
            cashFlow = cashFlow,
            insights = insights,
            streakSummary = streakSummary,
            todaySpentPaise = todaySpentPaise,
            todayExpenseCount = todayTx.size,
            balanceHidden = meta.balanceHidden,
            displayName = meta.displayName,
            walletSummaries = walletSummaries,
            totalWalletBalancePaise = totalWalletBalance,
            quickTemplates = quickTemplates,
            lastExpenseId = core.transactions.firstOrNull()?.id,
            recentTransactions = monthRecent,
            peopleSummary = peopleSummary,
            dueRecurringRules = dueRules,
            activeRecurringCount = meta.activeRules.size,
            nextUpcomingRule = nextUpcoming,
            weeklyAutoBackupEnabled = meta.weeklyAutoBackupEnabled,
            autoBackupStatus = meta.autoBackupStatus,
            lastVerifiedBackupAtMillis = meta.lastVerifiedBackupAtMillis,
            hasPendingBackupChanges = meta.hasPendingBackupChanges,
            feedbackMessage = meta.feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState()
    )

    fun toggleBalanceHidden() {
        val next = !uiState.value.balanceHidden
        localBalanceHiddenFlow.value = next
        viewModelScope.launch {
            preferencesRepository?.setBalanceHidden(next)
        }
    }

    fun previousMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.minusMonths(1)
    }

    fun nextMonth() {
        val current = YearMonthKey.now()
        val candidate = selectedMonthFlow.value.plusMonths(1)
        selectedMonthFlow.value = if (candidate > current) current else candidate
    }

    fun resetToCurrentMonth() {
        selectedMonthFlow.value = YearMonthKey.now()
    }

    fun logDueRuleNow(ruleId: Long, title: String) {
        viewModelScope.launch {
            val created = repository.logDueRecurringRuleNow(ruleId)
            feedbackFlow.value = if (created != null) {
                "Logged \"$title\" & scheduled next cycle."
            } else {
                "Could not log \"$title\"."
            }
        }
    }

    fun skipDueRule(ruleId: Long, title: String) {
        viewModelScope.launch {
            repository.skipDueRecurringRule(ruleId)
            feedbackFlow.value = "Skipped \"$title\" until next cycle."
        }
    }

    fun clearFeedback() {
        feedbackFlow.value = null
    }

    class Factory(
        private val repository: LedgerRepository,
        private val preferencesRepository: PreferencesRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(repository, preferencesRepository) as T
        }
    }
}
