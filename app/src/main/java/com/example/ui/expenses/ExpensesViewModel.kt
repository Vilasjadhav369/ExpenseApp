package com.example.ui.expenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.CategoryEntity
import com.example.data.db.TransactionWithCategory
import com.example.data.repository.LedgerRepository
import com.example.domain.ExpenseFilterCriteria
import com.example.domain.ExpenseFilterEngine
import com.example.domain.FilterableExpense
import com.example.ui.components.LedgerDateFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ExpenseDateGroup(
    val dayBucketMillis: Long,
    val headerLabel: String,
    val dayMyShareTotalPaise: Long,
    val items: List<TransactionWithCategory>
)

data class ExpensesUiState(
    val isLoading: Boolean = true,
    val groups: List<ExpenseDateGroup> = emptyList(),
    val filteredCount: Int = 0,
    val filteredMyShareTotalPaise: Long = 0L,
    val categories: List<CategoryEntity> = emptyList(),
    val allCategories: List<CategoryEntity> = emptyList(),
    val filter: ExpenseFilterCriteria = ExpenseFilterCriteria()
)

class ExpensesViewModel(
    private val repository: LedgerRepository
) : ViewModel() {

    private val filterFlow = MutableStateFlow(ExpenseFilterCriteria())

    val uiState: StateFlow<ExpensesUiState> = combine(
        repository.observeActiveTransactionsWithCategory(),
        repository.observeActiveCategories(),
        repository.observeAllCategories(),
        filterFlow
    ) { transactions, activeCats, allCats, criteria ->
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
        val matched = transactions.filter { it.id in matchedIds }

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
            filter = criteria
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ExpensesUiState()
    )

    fun setSearchQuery(query: String) {
        filterFlow.update { it.copy(query = query) }
    }

    fun toggleCategoryFilter(categoryId: Long) {
        filterFlow.update { current ->
            val updated = if (categoryId in current.categoryIds) {
                current.categoryIds - categoryId
            } else {
                current.categoryIds + categoryId
            }
            current.copy(categoryIds = updated)
        }
    }

    fun setDateRange(startMillis: Long?, endMillis: Long?) {
        filterFlow.update { it.copy(startDateMillis = startMillis, endDateMillis = endMillis) }
    }

    fun setAmountRange(minPaise: Long?, maxPaise: Long?) {
        filterFlow.update { it.copy(minAmountPaise = minPaise, maxAmountPaise = maxPaise) }
    }

    fun setSharedOnly(sharedOnly: Boolean) {
        filterFlow.update { it.copy(sharedOnly = sharedOnly) }
    }

    fun clearFilters() {
        filterFlow.value = ExpenseFilterCriteria()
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
