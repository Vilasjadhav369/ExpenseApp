package com.example.ui.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.BudgetEntity
import com.example.data.db.CategoryEntity
import com.example.data.db.MoneyReceivedEntity
import com.example.data.db.SavingsGoalEntity
import com.example.data.db.TransactionWithCategory
import com.example.data.repository.AppPreferences
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.AnalyticsExpenseRecord
import com.example.domain.BudgetCalculator
import com.example.domain.BudgetTargetRecord
import com.example.domain.CashFlowCalculator
import com.example.domain.CategoryInfo
import com.example.domain.ExpenseSpendRecord
import com.example.domain.MoneyReceivedRecord
import com.example.domain.MoneyReceivedSource
import com.example.domain.MonthInsightsSummary
import com.example.domain.MonthlyBudgetSummary
import com.example.domain.MonthlyCashFlowSummary
import com.example.domain.MonthlyTrendPoint
import com.example.domain.SpendAnalyticsEngine
import com.example.domain.StreakAndSavingsSummary
import com.example.domain.StreakCalculator
import com.example.domain.YearMonthKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BudgetsReportsUiState(
    val isLoading: Boolean = true,
    val selectedMonth: YearMonthKey = YearMonthKey.now(),
    val summary: MonthlyBudgetSummary? = null,
    val cashFlow: MonthlyCashFlowSummary? = null,
    val insights: MonthInsightsSummary? = null,
    val streakSummary: StreakAndSavingsSummary? = null,
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val sixMonthTrend: List<MonthlyTrendPoint> = emptyList(),
    val sixMonthTotalPaise: Long = 0L,
    val sixMonthAveragePaise: Long = 0L,
    val autoRolloverEnabled: Boolean = true,
    val feedbackMessage: String? = null
)

class BudgetsReportsViewModel(
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository? = null
) : ViewModel() {

    private val selectedMonthFlow = MutableStateFlow(YearMonthKey.now())
    private val feedbackFlow = MutableStateFlow<String?>(null)
    private val prefsFlow = preferencesRepository?.preferencesFlow ?: flowOf(AppPreferences())

    private data class BudgetsCoreData(
        val transactions: List<TransactionWithCategory>,
        val budgets: List<BudgetEntity>,
        val categories: List<CategoryEntity>,
        val moneyReceived: List<MoneyReceivedEntity>,
        val savingsGoals: List<SavingsGoalEntity>
    )

    private val budgetsCoreFlow = combine(
        repository.observeActiveTransactionsWithCategory(),
        repository.observeAllBudgets(),
        repository.observeAllCategories(),
        repository.observeActiveMoneyReceived(),
        repository.observeAllGoals()
    ) { transactions, budgets, categories, moneyReceived, goals ->
        BudgetsCoreData(transactions, budgets, categories, moneyReceived, goals)
    }

    init {
        viewModelScope.launch {
            val prefsRepo = preferencesRepository ?: return@launch
            combine(selectedMonthFlow, prefsFlow) { month, prefs -> month to prefs }
                .collect { (month, prefs) ->
                    val monthKey = month.toStorageString()
                    if (month >= YearMonthKey.now() &&
                        prefs.autoRolloverBudgetsEnabled &&
                        monthKey !in prefs.rolledOverBudgetMonths
                    ) {
                        repository.copyBudgetsFromLatestPriorMonth(month, overwriteExisting = false)
                        prefsRepo.markMonthRolledOver(monthKey)
                    }
                }
        }
    }

    val uiState: StateFlow<BudgetsReportsUiState> = combine(
        selectedMonthFlow,
        budgetsCoreFlow,
        prefsFlow,
        feedbackFlow
    ) { month, core, prefs, feedback ->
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
        val budgetRecords = core.budgets.map { b ->
            BudgetTargetRecord(b.yearMonth, b.categoryId, b.limitPaise)
        }
        val catInfos = core.categories.filter { !it.isArchived }.map { c ->
            CategoryInfo(c.id, c.name, c.iconKey, c.colorArgb)
        }
        val inflowRecords = core.moneyReceived.map { entry ->
            MoneyReceivedRecord(
                id = entry.id,
                amountPaise = entry.amountPaise,
                source = MoneyReceivedSource.fromStorage(entry.source),
                timestampMillis = entry.timestampMillis,
                isDeleted = entry.isDeleted
            )
        }

        val summary = BudgetCalculator.calculateMonthlySummary(
            yearMonth = month,
            transactions = spendRecords,
            budgets = budgetRecords,
            categories = catInfos
        )
        val cashFlow = CashFlowCalculator.calculateMonthlyCashFlow(
            yearMonth = month,
            inflows = inflowRecords,
            expenses = spendRecords
        )
        val insights = SpendAnalyticsEngine.calculateMonthInsights(
            yearMonth = month,
            expenses = analyticsRecords,
            totalReceivedPaise = cashFlow.totalReceivedPaise,
            overallBudgetLimitPaise = summary.overallBudget.limitPaise
        )
        val streakSummary = StreakCalculator.calculate(
            yearMonth = month,
            transactions = spendRecords,
            totalReceivedPaise = cashFlow.totalReceivedPaise,
            totalSpentPaise = cashFlow.totalSpentPaise
        )
        val trend = BudgetCalculator.calculateSixMonthTrend(
            endMonth = month,
            transactions = spendRecords
        )
        val sixTotal = trend.sumOf { it.spentPaise }
        val sixAvg = sixTotal / 6L

        BudgetsReportsUiState(
            isLoading = false,
            selectedMonth = month,
            summary = summary,
            cashFlow = cashFlow,
            insights = insights,
            streakSummary = streakSummary,
            savingsGoals = core.savingsGoals,
            sixMonthTrend = trend,
            sixMonthTotalPaise = sixTotal,
            sixMonthAveragePaise = sixAvg,
            autoRolloverEnabled = prefs.autoRolloverBudgetsEnabled,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BudgetsReportsUiState()
    )

    fun previousMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedMonthFlow.value = selectedMonthFlow.value.plusMonths(1)
    }

    fun saveBudget(categoryId: Long?, limitPaise: Long) {
        val monthKey = selectedMonthFlow.value.toStorageString()
        viewModelScope.launch {
            repository.saveBudget(monthKey, categoryId, limitPaise)
        }
    }

    fun copyFromPreviousMonth() {
        val target = selectedMonthFlow.value
        viewModelScope.launch {
            val result = repository.copyBudgetsFromLatestPriorMonth(target, overwriteExisting = true)
            preferencesRepository?.markMonthRolledOver(target.toStorageString())
            feedbackFlow.value = if (result.copiedCount > 0 && result.sourceMonth != null) {
                val noun = if (result.copiedCount == 1) "budget" else "budgets"
                "Copied ${result.copiedCount} $noun from ${result.sourceMonth.displayTitle()}"
            } else {
                "No budgets found in earlier months"
            }
        }
    }

    fun saveSavingsGoal(title: String, targetPaise: Long, savedPaise: Long) {
        val monthKey = selectedMonthFlow.value.toStorageString()
        viewModelScope.launch {
            runCatching {
                repository.saveSavingsGoal(
                    title = title,
                    targetPaise = targetPaise,
                    savedPaise = savedPaise,
                    targetMonthKey = monthKey
                )
            }.onSuccess {
                feedbackFlow.value = "Savings goal saved."
            }
        }
    }

    fun contributeSavingsGoal(goalId: Long, deltaPaise: Long) {
        viewModelScope.launch {
            repository.contributeSavingsGoal(goalId, deltaPaise)
        }
    }

    fun deleteSavingsGoal(goalId: Long) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(goalId)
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
            return BudgetsReportsViewModel(repository, preferencesRepository) as T
        }
    }
}
