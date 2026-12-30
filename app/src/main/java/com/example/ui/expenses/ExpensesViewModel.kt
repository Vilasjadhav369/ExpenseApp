package com.example.ui.expenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.CategoryEntity
import com.example.data.db.TransactionWithCategory
import com.example.data.repository.LedgerRepository
import com.example.domain.BudgetCalculator
import com.example.domain.CalendarAggregator
import com.example.domain.CalendarMonthGrid
import com.example.domain.ExpenseFilterCriteria
import com.example.domain.ExpenseFilterEngine
import com.example.domain.ExpenseSpendRecord
import com.example.domain.FilterableExpense
import com.example.domain.MoneyFormatter
import com.example.domain.YearMonthKey
import com.example.ui.components.LedgerDateFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ExpenseDatePreset {
    ALL,
    THIS_MONTH,
    LAST_7,
    LAST_30
}

data class ExpenseDateGroup(
    val dayBucketMillis: Long,
    val headerLabel: String,
    val dayMyShareTotalPaise: Long,
    val items: List<TransactionWithCategory>
)

private data class ExpenseFilterFormState(
    val criteria: ExpenseFilterCriteria = ExpenseFilterCriteria(),
    val datePreset: ExpenseDatePreset = ExpenseDatePreset.ALL,
    val minAmountText: String = "",
    val maxAmountText: String = "",
    val showCalendarView: Boolean = false,
    val calendarMonth: YearMonthKey = YearMonthKey.now(),
    val selectedCalendarDay: Int? = null
)

data class ExpensesUiState(
    val isLoading: Boolean = true,
    val groups: List<ExpenseDateGroup> = emptyList(),
    val filteredCount: Int = 0,
    val filteredMyShareTotalPaise: Long = 0L,
    val categories: List<CategoryEntity> = emptyList(),
    val allCategories: List<CategoryEntity> = emptyList(),
    val filter: ExpenseFilterCriteria = ExpenseFilterCriteria(),
    val selectedDatePreset: ExpenseDatePreset = ExpenseDatePreset.ALL,
    val minAmountText: String = "",
    val maxAmountText: String = "",
    val showCalendarView: Boolean = false,
    val calendarGrid: CalendarMonthGrid? = null,
    val selectedCalendarDay: Int? = null
)

class ExpensesViewModel(
    private val repository: LedgerRepository
) : ViewModel() {

    private val filterFormFlow = MutableStateFlow(ExpenseFilterFormState())

    val uiState: StateFlow<ExpensesUiState> = combine(
        repository.observeActiveTransactionsWithCategory(),
        repository.observeActiveCategories(),
        repository.observeAllCategories(),
        filterFormFlow
    ) { transactions, activeCats, allCats, form ->
        val criteria = form.criteria
        val filterable = transactions.map { tx ->
            FilterableExpense(
                id = tx.id,
                totalAmountPaise = tx.totalAmountPaise,
                mySharePaise = tx.mySharePaise,
                categoryId = tx.categoryId,
                categoryName = tx.categoryName,
                timestampMillis = tx.timestampMillis,
                note = tx.note,
                paymentMethod = tx.paymentMethod,
                isShared = tx.isShared,
                isDeleted = tx.isDeleted
            )
        }
        val matchedIds = ExpenseFilterEngine.filter(filterable, criteria).map { it.id }.toSet()
        val matched = transactions
            .filter { it.id in matchedIds }
            .let { list ->
                val day = form.selectedCalendarDay
                if (form.showCalendarView && day != null) {
                    list.filter { CalendarAggregator.isSameLocalDay(it.timestampMillis, form.calendarMonth, day) }
                } else {
                    list
                }
            }

        val spendRecords = transactions.map { tx ->
            ExpenseSpendRecord(
                id = tx.id,
                mySharePaise = tx.mySharePaise,
                totalAmountPaise = tx.totalAmountPaise,
                categoryId = tx.categoryId,
                timestampMillis = tx.timestampMillis,
                isDeleted = tx.isDeleted
            )
        }
        val calendarGrid = CalendarAggregator.aggregateMonth(form.calendarMonth, spendRecords)

        val grouped = matched
            .groupBy { LedgerDateFormatter.dayBucketKey(it.timestampMillis) }
            .entries
            .sortedByDescending { it.key }
            .map { (bucket, list) ->
                ExpenseDateGroup(
                    dayBucketMillis = bucket,
                    headerLabel = LedgerDateFormatter.formatDateGroupHeader(bucket),
                    dayMyShareTotalPaise = list.sumOf { it.mySharePaise },
                    items = list
                )
            }

        ExpensesUiState(
            isLoading = false,
            groups = grouped,
            filteredCount = matched.size,
            filteredMyShareTotalPaise = matched.sumOf { it.mySharePaise },
            categories = activeCats,
            allCategories = allCats,
            filter = criteria,
            selectedDatePreset = form.datePreset,
            minAmountText = form.minAmountText,
            maxAmountText = form.maxAmountText,
            showCalendarView = form.showCalendarView,
            calendarGrid = calendarGrid,
            selectedCalendarDay = form.selectedCalendarDay
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ExpensesUiState()
    )

    fun setSearchQuery(query: String) {
        filterFormFlow.update { it.copy(criteria = it.criteria.copy(query = query)) }
    }

    fun toggleCategoryFilter(categoryId: Long) {
        filterFormFlow.update { form ->
            val current = form.criteria
            val updated = if (categoryId in current.categoryIds) {
                current.categoryIds - categoryId
            } else {
                current.categoryIds + categoryId
            }
            form.copy(criteria = current.copy(categoryIds = updated))
        }
    }

    fun setDatePreset(preset: ExpenseDatePreset) {
        val (start, end) = when (preset) {
            ExpenseDatePreset.ALL -> null to null
            ExpenseDatePreset.THIS_MONTH -> {
                val (s, endExcl) = BudgetCalculator.monthBoundsMillis(YearMonthKey.now())
                s to (endExcl - 1L)
            }
            ExpenseDatePreset.LAST_7 -> {
                val now = System.currentTimeMillis()
                (now - 7L * 24L * 3600L * 1000L) to now
            }
            ExpenseDatePreset.LAST_30 -> {
                val now = System.currentTimeMillis()
                (now - 30L * 24L * 3600L * 1000L) to now
            }
        }
        filterFormFlow.update { form ->
            form.copy(
                datePreset = preset,
                criteria = form.criteria.copy(startDateMillis = start, endDateMillis = end)
            )
        }
    }

    fun setMinAmountText(text: String) {
        filterFormFlow.update { form ->
            val minPaise = if (text.isBlank()) null else MoneyFormatter.parseRupeeInputToPaise(text)
            form.copy(
                minAmountText = text,
                criteria = form.criteria.copy(minAmountPaise = minPaise)
            )
        }
    }

    fun setMaxAmountText(text: String) {
        filterFormFlow.update { form ->
            val maxPaise = if (text.isBlank()) null else MoneyFormatter.parseRupeeInputToPaise(text)
            form.copy(
                maxAmountText = text,
                criteria = form.criteria.copy(maxAmountPaise = maxPaise)
            )
        }
    }

    fun setSharedOnly(sharedOnly: Boolean) {
        filterFormFlow.update { it.copy(criteria = it.criteria.copy(sharedOnly = sharedOnly)) }
    }

    fun clearFilters() {
        filterFormFlow.update {
            ExpenseFilterFormState(
                showCalendarView = it.showCalendarView,
                calendarMonth = it.calendarMonth
            )
        }
    }

    fun toggleCalendarView() {
        filterFormFlow.update {
            it.copy(
                showCalendarView = !it.showCalendarView,
                selectedCalendarDay = null
            )
        }
    }

    fun selectCalendarDay(day: Int?) {
        filterFormFlow.update { form ->
            val next = if (form.selectedCalendarDay == day) null else day
            form.copy(selectedCalendarDay = next)
        }
    }

    fun previousCalendarMonth() {
        filterFormFlow.update {
            it.copy(
                calendarMonth = it.calendarMonth.minusMonths(1),
                selectedCalendarDay = null
            )
        }
    }

    fun nextCalendarMonth() {
        val now = YearMonthKey.now()
        filterFormFlow.update {
            val candidate = it.calendarMonth.plusMonths(1)
            it.copy(
                calendarMonth = if (candidate > now) now else candidate,
                selectedCalendarDay = null
            )
        }
    }

    fun softDeleteExpense(transactionId: Long) {
        viewModelScope.launch {
            repository.softDeleteExpense(transactionId)
        }
    }

    fun restoreExpense(transactionId: Long) {
        viewModelScope.launch {
            repository.restoreExpense(transactionId)
        }
    }

    fun addCategory(name: String, iconKey: String, colorArgb: Long) {
        viewModelScope.launch {
            runCatching { repository.addCategory(name, iconKey, colorArgb) }
        }
    }

    fun updateCategory(category: CategoryEntity) {
        viewModelScope.launch {
            runCatching { repository.updateCategory(category) }
        }
    }

    fun toggleCategoryArchived(categoryId: Long, archived: Boolean) {
        viewModelScope.launch {
            repository.archiveCategory(categoryId, archived)
        }
    }

    class Factory(private val repository: LedgerRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExpensesViewModel(repository) as T
        }
    }
}
