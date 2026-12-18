package com.example.ui.income

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.MoneyReceivedEntity
import com.example.data.repository.LedgerRepository
import com.example.domain.BudgetCalculator
import com.example.domain.MoneyReceivedSource
import com.example.domain.YearMonthKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MoneyReceivedUiState(
    val isLoading: Boolean = true,
    val currentMonth: YearMonthKey = YearMonthKey.now(),
    val selectedSourceFilter: MoneyReceivedSource? = null,
    val monthTotalPaise: Long = 0L,
    val filteredTotalPaise: Long = 0L,
    val entries: List<MoneyReceivedEntity> = emptyList()
)

class MoneyReceivedViewModel(
    private val repository: LedgerRepository
) : ViewModel() {

    private val selectedSourceFlow = MutableStateFlow<MoneyReceivedSource?>(null)
    private val currentMonth = YearMonthKey.now()

    val uiState: StateFlow<MoneyReceivedUiState> = combine(
        repository.observeActiveMoneyReceived(),
        selectedSourceFlow
    ) { allEntries, sourceFilter ->
        val (monthStart, monthEndExcl) = BudgetCalculator.monthBoundsMillis(currentMonth)
        val monthTotal = allEntries
            .asSequence()
            .filter { it.timestampMillis >= monthStart && it.timestampMillis < monthEndExcl }
            .sumOf { it.amountPaise }

        val filtered = if (sourceFilter == null) {
            allEntries
        } else {
            allEntries.filter { MoneyReceivedSource.fromStorage(it.source) == sourceFilter }
        }

        MoneyReceivedUiState(
            isLoading = false,
            currentMonth = currentMonth,
            selectedSourceFilter = sourceFilter,
            monthTotalPaise = monthTotal,
            filteredTotalPaise = filtered.sumOf { it.amountPaise },
            entries = filtered
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MoneyReceivedUiState()
    )

    fun selectSourceFilter(source: MoneyReceivedSource?) {
        selectedSourceFlow.value = source
    }

    fun softDelete(id: Long) {
        viewModelScope.launch {
            repository.softDeleteMoneyReceived(id)
        }
    }

    fun restore(id: Long) {
        viewModelScope.launch {
            repository.restoreMoneyReceived(id)
        }
    }

    class Factory(private val repository: LedgerRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MoneyReceivedViewModel(repository) as T
        }
    }
}
