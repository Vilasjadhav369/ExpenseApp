package com.example.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.RecurringRuleEntity
import com.example.data.db.TransactionWithCategory
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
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
import com.example.domain.YearMonthKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    val quickTemplates: List<QuickExpenseTemplate> = emptyList(),
    val recentTransactions: List<TransactionWithCategory> = emptyList(),
    val peopleSummary: NetLedgerSummary = NetLedgerSummary(0L, 0L, 0L),
    val dueRecurringRules: List<HomeDueRule> = emptyList(),
    val activeRecurringCount: Int = 0,
    val nextUpcomingRule: HomeDueRule? = null,
    val feedbackMessage: String? = null
)

class HomeViewModel(
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository? = null
) : ViewModel() {

    private val selectedMonthFlow = MutableStateFlow(YearMonthKey.now())
    private val feedbackFlow = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            val prefsRepo = preferencesRepository ?: return@launch
            val prefs = prefsRepo.preferencesFlow.first()
            val liveMonth = YearMonthKey.now()
            val monthKey = liveMonth.toStorageString()
            if (prefs.autoRolloverBudgetsEnabled && monthKey !in prefs.rolledOverBudgetMonths) {
                repository.copyBudgetsFromLatestPriorMonth(liveMonth, overwriteExisting = false)
                prefsRepo.markMonthRolledOver(monthKey)
            }
        }
    }

    private val ledgerCoreFlow = combine(
        repository.observeActiveTransactionsWithCategory(),
        repository.observeAllCategories(),
        repository.observeAllBudgets(),
        repository.observeActivePeopleWithBalances()
    ) { transactions, categories, budgets, people ->
        LedgerCoreData(transactions, categories, budgets, people)
    }

    private data class LedgerCoreData(
        val transactions: List<TransactionWithCategory>,
        val categories: List<com.example.data.db.CategoryEntity>,
        val budgets: List<com.example.data.db.BudgetEntity>,
        val people: List<com.example.data.db.PersonWithBalance>
    )

    val uiState: StateFlow<HomeUiState> = combine(
        selectedMonthFlow,
        ledgerCoreFlow,
        repository.observeActiveMoneyReceived(),
        repository.observeActiveRecurringRules(),
        feedbackFlow
    ) { selectedMonth, core, moneyReceived, activeRules, feedback ->
        val nowMillis = System.currentTimeMillis()
        val liveCurrentMonth = YearMonthKey.fromEpochMillis(nowMillis)
        val clampedMonth = if (selectedMonth > liveCurrentMonth) liveCurrentMonth else selectedMonth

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
        val inflowRecords = moneyReceived.map { entry ->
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

        val (monthStart, monthEndExcl) = BudgetCalculator.monthBoundsMillis(clampedMonth)
        val monthRecent = core.transactions
            .filter { tx -> tx.timestampMillis >= monthStart && tx.timestampMillis < monthEndExcl }
            .take(5)

        val peopleSummary = LedgerService.summarizeNetBalances(
            core.people.associate { it.id to it.balancePaise }
        )

        val evaluatedRules = activeRules.map { rule ->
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
            quickTemplates = quickTemplates,
            recentTransactions = monthRecent,
            peopleSummary = peopleSummary,
            dueRecurringRules = dueRules,
            activeRecurringCount = activeRules.size,
            nextUpcomingRule = nextUpcoming,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState()
    )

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
