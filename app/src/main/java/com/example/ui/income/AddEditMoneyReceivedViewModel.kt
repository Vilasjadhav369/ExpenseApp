package com.example.ui.income

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.LedgerRepository
import com.example.domain.MoneyFormatter
import com.example.domain.MoneyReceivedSource
import com.example.domain.PaymentDateTimeUtils
import com.example.ui.components.AmountInputBuffer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddEditMoneyReceivedUiState(
    val editingEntryId: Long? = null,
    val fromRecurringRuleId: Long? = null,
    val recurringRuleTitle: String? = null,
    val amountInput: String = "",
    val selectedSource: MoneyReceivedSource = MoneyReceivedSource.PARENTS,
    val paymentMethod: String = "UPI",
    val timestampMillis: Long = System.currentTimeMillis(),
    val note: String = "",
    val saveError: String? = null,
    val isSaving: Boolean = false,
    val savedSuccessfully: Boolean = false,
    val isDirty: Boolean = false
) {
    val amountPaise: Long
        get() = MoneyFormatter.parseRupeeInputToPaise(amountInput) ?: 0L
}

class AddEditMoneyReceivedViewModel(
    private val repository: LedgerRepository,
    private val existingEntryId: Long?,
    private val recurringRuleId: Long?
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AddEditMoneyReceivedUiState(
            editingEntryId = existingEntryId,
            fromRecurringRuleId = recurringRuleId
        )
    )
    val uiState: StateFlow<AddEditMoneyReceivedUiState> = _uiState.asStateFlow()

    private data class ReceivedFormSnapshot(
        val amountInput: String,
        val selectedSource: MoneyReceivedSource,
        val paymentMethod: String,
        val timestampMillis: Long,
        val note: String
    )

    private var baseline: ReceivedFormSnapshot? = null

    private fun snapshotOf(s: AddEditMoneyReceivedUiState) = ReceivedFormSnapshot(
        amountInput = s.amountInput,
        selectedSource = s.selectedSource,
        paymentMethod = s.paymentMethod,
        timestampMillis = s.timestampMillis,
        note = s.note
    )

    private fun withDirtyFlag(s: AddEditMoneyReceivedUiState): AddEditMoneyReceivedUiState {
        val base = baseline ?: return s.copy(isDirty = s.amountInput.isNotEmpty() || s.note.isNotEmpty())
        return s.copy(isDirty = snapshotOf(s) != base)
    }

    init {
        when {
            existingEntryId != null && existingEntryId > 0L -> loadExistingEntry(existingEntryId)
            recurringRuleId != null && recurringRuleId > 0L -> prefillFromRecurringRule(recurringRuleId)
        }
    }

    private fun loadExistingEntry(id: Long) {
        viewModelScope.launch {
            val entry = repository.getMoneyReceivedById(id) ?: return@launch
            _uiState.update {
                val updated = it.copy(
                    editingEntryId = entry.id,
                    amountInput = MoneyFormatter.paiseToEditableString(entry.amountPaise),
                    selectedSource = MoneyReceivedSource.fromStorage(entry.source),
                    paymentMethod = entry.paymentMethod,
                    timestampMillis = entry.timestampMillis,
                    note = entry.note,
                    isDirty = false
                )
                baseline = snapshotOf(updated)
                updated
            }
        }
    }

    private fun prefillFromRecurringRule(ruleId: Long) {
        viewModelScope.launch {
            val rule = repository.getRecurringRuleById(ruleId) ?: return@launch
            _uiState.update {
                val updated = it.copy(
                    fromRecurringRuleId = rule.id,
                    recurringRuleTitle = rule.title,
                    amountInput = MoneyFormatter.paiseToEditableString(rule.amountPaise),
                    selectedSource = MoneyReceivedSource.fromStorage(rule.incomeSource),
                    paymentMethod = rule.paymentMethod,
                    timestampMillis = System.currentTimeMillis(),
                    note = rule.note.ifBlank { rule.title },
                    isDirty = true
                )
                baseline = snapshotOf(updated)
                updated
            }
        }
    }

    fun onKeypadDigit(digit: Char) {
        _uiState.update {
            withDirtyFlag(
                it.copy(
                    amountInput = AmountInputBuffer.appendDigit(it.amountInput, digit),
                    saveError = null
                )
            )
        }
    }

    fun onKeypadDecimal() {
        _uiState.update {
            withDirtyFlag(
                it.copy(
                    amountInput = AmountInputBuffer.appendDecimal(it.amountInput),
                    saveError = null
                )
            )
        }
    }

    fun onKeypadBackspace() {
        _uiState.update {
            withDirtyFlag(
                it.copy(
                    amountInput = AmountInputBuffer.backspace(it.amountInput),
                    saveError = null
                )
            )
        }
    }

    fun selectSource(source: MoneyReceivedSource) {
        _uiState.update { withDirtyFlag(it.copy(selectedSource = source, saveError = null)) }
    }

    fun selectPaymentMethod(method: String) {
        _uiState.update { withDirtyFlag(it.copy(paymentMethod = method)) }
    }

    fun setDateMillis(utcDateMillis: Long) {
        _uiState.update { state ->
            withDirtyFlag(
                state.copy(
                    timestampMillis = PaymentDateTimeUtils.mergeUtcDatePreservingLocalTime(
                        currentMillis = state.timestampMillis,
                        selectedUtcDateMillis = utcDateMillis
                    )
                )
            )
        }
    }

    fun setTimeOfDay(hour24: Int, minute: Int) {
        _uiState.update { state ->
            withDirtyFlag(
                state.copy(
                    timestampMillis = PaymentDateTimeUtils.mergeLocalTimePreservingDate(
                        currentMillis = state.timestampMillis,
                        hour24 = hour24,
                        minute = minute
                    )
                )
            )
        }
    }

    fun setNote(note: String) {
        _uiState.update { withDirtyFlag(it.copy(note = note)) }
    }

    fun deleteEditingEntry() {
        val id = _uiState.value.editingEntryId ?: return
        if (id <= 0L) return
        viewModelScope.launch {
            repository.softDeleteMoneyReceived(id)
            _uiState.update { it.copy(savedSuccessfully = true) }
        }
    }

    fun save() {
        val state = _uiState.value
        val paise = state.amountPaise
        if (paise <= 0L) {
            _uiState.update { it.copy(saveError = "Enter an amount greater than ₹0.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, saveError = null) }
            runCatching {
                repository.saveMoneyReceived(
                    existingId = state.editingEntryId,
                    amountPaise = paise,
                    source = state.selectedSource,
                    paymentMethod = state.paymentMethod,
                    timestampMillis = state.timestampMillis,
                    note = state.note,
                    advanceRecurringRuleId = state.fromRecurringRuleId
                )
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, savedSuccessfully = true) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        saveError = err.message ?: "Failed to save money received."
                    )
                }
            }
        }
    }

    class Factory(
        private val repository: LedgerRepository,
        private val existingEntryId: Long?,
        private val recurringRuleId: Long?
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AddEditMoneyReceivedViewModel(repository, existingEntryId, recurringRuleId) as T
        }
    }
}
