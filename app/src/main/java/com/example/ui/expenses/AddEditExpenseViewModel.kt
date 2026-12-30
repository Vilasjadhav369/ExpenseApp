package com.example.ui.expenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.AccountEntity
import com.example.data.db.AccountTypes
import com.example.data.db.CategoryEntity
import com.example.data.db.PersonWithBalance
import com.example.data.repository.LedgerRepository
import com.example.domain.AnalyticsExpenseRecord
import com.example.domain.AutoCategoryMatcher
import com.example.domain.CategoryInfo
import com.example.domain.MoneyFormatter
import com.example.domain.PaymentDateTimeUtils
import com.example.domain.QuickExpenseTemplate
import com.example.domain.QuickRepeatEngine
import com.example.domain.SplitCalculationResult
import com.example.domain.SplitCalculator
import com.example.domain.SplitMode
import com.example.domain.SplitParticipantInput
import com.example.ui.components.AmountInputBuffer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AddEditExpenseUiState(
    val editingExpenseId: Long? = null,
    val amountInput: String = "",
    val selectedCategoryId: Long? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val note: String = "",
    val paymentMethod: String = "UPI",
    val selectedAccountId: Long? = null,
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val people: List<PersonWithBalance> = emptyList(),
    val quickTemplates: List<QuickExpenseTemplate> = emptyList(),
    val autoMatchedCategoryName: String? = null,
    // Shared expense controls
    val isShared: Boolean = false,
    val paidByPersonId: Long? = null, // null = Me
    val splitMode: SplitMode = SplitMode.EQUAL,
    val includeMeInSplit: Boolean = true,
    val selectedPersonIds: Set<Long> = emptySet(),
    val exactInputsByKey: Map<Long, String> = emptyMap(), // key -1L = Me, else personId
    val percentInputsByKey: Map<Long, String> = emptyMap(), // key -1L = Me, else personId
    val previewResult: SplitCalculationResult? = null,
    val splitError: String? = null,
    val saveError: String? = null,
    val isSaving: Boolean = false,
    val savedSuccessfully: Boolean = false,
    val isDirty: Boolean = false
) {
    val totalAmountPaise: Long
        get() = MoneyFormatter.parseRupeeInputToPaise(amountInput) ?: 0L
}

class AddEditExpenseViewModel(
    private val repository: LedgerRepository,
    private val existingExpenseId: Long?,
    private val recurringRuleId: Long? = null,
    private val repeatExpenseId: Long? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(AddEditExpenseUiState(editingExpenseId = existingExpenseId))
    val uiState: StateFlow<AddEditExpenseUiState> = _uiState.asStateFlow()

    private var categoryManuallyPicked: Boolean =
        (existingExpenseId != null && existingExpenseId > 0L) ||
            (recurringRuleId != null && recurringRuleId > 0L) ||
            (repeatExpenseId != null && repeatExpenseId > 0L)

    private data class ExpenseFormSnapshot(
        val amountInput: String,
        val selectedCategoryId: Long?,
        val timestampMillis: Long,
        val note: String,
        val paymentMethod: String,
        val selectedAccountId: Long?,
        val isShared: Boolean,
        val paidByPersonId: Long?,
        val splitMode: SplitMode,
        val includeMeInSplit: Boolean,
        val selectedPersonIds: Set<Long>,
        val exactInputsByKey: Map<Long, String>,
        val percentInputsByKey: Map<Long, String>
    )

    private var baseline: ExpenseFormSnapshot? = null

    private fun snapshotOf(s: AddEditExpenseUiState): ExpenseFormSnapshot = ExpenseFormSnapshot(
        amountInput = s.amountInput,
        selectedCategoryId = s.selectedCategoryId,
        timestampMillis = s.timestampMillis,
        note = s.note,
        paymentMethod = s.paymentMethod,
        selectedAccountId = s.selectedAccountId,
        isShared = s.isShared,
        paidByPersonId = s.paidByPersonId,
        splitMode = s.splitMode,
        includeMeInSplit = s.includeMeInSplit,
        selectedPersonIds = s.selectedPersonIds,
        exactInputsByKey = s.exactInputsByKey,
        percentInputsByKey = s.percentInputsByKey
    )

    private fun withDirtyFlag(s: AddEditExpenseUiState): AddEditExpenseUiState {
        val base = baseline ?: return s.copy(
            isDirty = s.amountInput.isNotEmpty() || s.note.isNotEmpty() || s.isShared
        )
        return s.copy(isDirty = snapshotOf(s) != base)
    }

    init {
        viewModelScope.launch {
            repository.observeActiveCategories().collect { cats ->
                _uiState.update { state ->
                    val chosen = state.selectedCategoryId ?: cats.firstOrNull()?.id
                    state.copy(categories = cats, selectedCategoryId = chosen)
                }
            }
        }
        viewModelScope.launch {
            repository.observeActivePeopleWithBalances().collect { people ->
                _uiState.update { it.copy(people = people) }
            }
        }
        viewModelScope.launch {
            repository.observeActiveAccounts().collect { accs ->
                _uiState.update { state ->
                    val chosen = state.selectedAccountId?.takeIf { id -> accs.any { it.id == id } }
                        ?: accs.firstOrNull {
                            AccountTypes.paymentMethodLabelForType(it.type).equals(state.paymentMethod, ignoreCase = true)
                        }?.id
                        ?: accs.firstOrNull()?.id
                    state.copy(accounts = accs, selectedAccountId = chosen)
                }
            }
        }
        if (existingExpenseId == null || existingExpenseId <= 0L) {
            viewModelScope.launch {
                repository.observeActiveTransactionsWithCategory().collect { txs ->
                    val templates = QuickRepeatEngine.buildTemplates(
                        records = txs.map { tx ->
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
                        },
                        limit = 6
                    )
                    _uiState.update { it.copy(quickTemplates = templates) }
                }
            }
        }
        when {
            existingExpenseId != null && existingExpenseId > 0L -> loadExistingExpense(existingExpenseId)
            recurringRuleId != null && recurringRuleId > 0L -> prefillFromRecurringRule(recurringRuleId)
            repeatExpenseId != null && repeatExpenseId > 0L -> prefillFromRepeatExpense(repeatExpenseId)
        }
    }

    private fun prefillFromRecurringRule(ruleId: Long) {
        viewModelScope.launch {
            val rule = repository.getRecurringRuleById(ruleId) ?: return@launch
            _uiState.update { state ->
                val updated = state.copy(
                    amountInput = MoneyFormatter.paiseToEditableString(rule.amountPaise),
                    selectedCategoryId = rule.categoryId ?: state.selectedCategoryId,
                    paymentMethod = rule.paymentMethod,
                    timestampMillis = System.currentTimeMillis(),
                    note = rule.note.ifBlank { rule.title },
                    isDirty = true
                )
                baseline = snapshotOf(updated)
                updated.copy(isDirty = true)
            }
        }
    }

    private fun prefillFromRepeatExpense(sourceId: Long) {
        viewModelScope.launch {
            val editable = repository.getEditableExpense(sourceId) ?: return@launch
            val tx = editable.transaction
            _uiState.update { state ->
                val updated = recomputeSplitPreview(
                    state.copy(
                        editingExpenseId = null,
                        amountInput = MoneyFormatter.paiseToEditableString(tx.totalAmountPaise),
                        selectedCategoryId = tx.categoryId,
                        paymentMethod = tx.paymentMethod,
                        selectedAccountId = tx.accountId ?: state.selectedAccountId,
                        timestampMillis = System.currentTimeMillis(),
                        note = tx.note,
                        autoMatchedCategoryName = null
                    )
                )
                baseline = snapshotOf(updated)
                updated.copy(isDirty = true)
            }
        }
    }

    private fun loadExistingExpense(id: Long) {
        viewModelScope.launch {
            val editable = repository.getEditableExpense(id) ?: return@launch
            val tx = editable.transaction
            val splits = editable.splits

            val includeMe = splits.any { it.personId == null } || !tx.isShared
            val selectedIds = splits.mapNotNull { it.personId }.toSet()
            val mode = splits.firstOrNull()?.splitMode?.let {
                runCatching { SplitMode.valueOf(it) }.getOrDefault(SplitMode.EQUAL)
            } ?: SplitMode.EQUAL

            val exactMap = splits.associate { s ->
                (s.personId ?: ME_KEY) to MoneyFormatter.paiseToEditableString(s.sharePaise)
            }
            val pctMap = splits.mapNotNull { s ->
                s.percentageBasisPoints?.let { bp ->
                    (s.personId ?: ME_KEY) to SplitCalculator.formatBasisPoints(bp)
                }
            }.toMap()

            _uiState.update { state ->
                val updated = recomputeSplitPreview(
                    state.copy(
                        editingExpenseId = tx.id,
                        amountInput = MoneyFormatter.paiseToEditableString(tx.totalAmountPaise),
                        selectedCategoryId = tx.categoryId,
                        timestampMillis = tx.timestampMillis,
                        note = tx.note,
                        paymentMethod = tx.paymentMethod,
                        selectedAccountId = tx.accountId ?: state.selectedAccountId,
                        isShared = tx.isShared,
                        paidByPersonId = tx.paidByPersonId,
                        splitMode = mode,
                        includeMeInSplit = includeMe,
                        selectedPersonIds = selectedIds,
                        exactInputsByKey = exactMap,
                        percentInputsByKey = pctMap,
                        isDirty = false
                    )
                )
                baseline = snapshotOf(updated)
                updated
            }
        }
    }

    fun applyQuickTemplate(template: QuickExpenseTemplate) {
        categoryManuallyPicked = true
        _uiState.update { state ->
            val validCatId = if (state.categories.any { it.id == template.categoryId }) {
                template.categoryId
            } else {
                state.selectedCategoryId
            }
            withDirtyFlag(
                recomputeSplitPreview(
                    state.copy(
                        amountInput = MoneyFormatter.paiseToEditableString(template.amountPaise),
                        selectedCategoryId = validCatId,
                        paymentMethod = template.paymentMethod,
                        note = template.title,
                        autoMatchedCategoryName = null,
                        saveError = null
                    )
                )
            )
        }
    }

    fun onKeypadDigit(digit: Char) {
        _uiState.update { state ->
            withDirtyFlag(
                recomputeSplitPreview(
                    state.copy(
                        amountInput = AmountInputBuffer.appendDigit(state.amountInput, digit),
                        saveError = null
                    )
                )
            )
        }
    }

    fun onKeypadDecimal() {
        _uiState.update { state ->
            withDirtyFlag(
                recomputeSplitPreview(
                    state.copy(
                        amountInput = AmountInputBuffer.appendDecimal(state.amountInput),
                        saveError = null
                    )
                )
            )
        }
    }

    fun onKeypadBackspace() {
        _uiState.update { state ->
            withDirtyFlag(
                recomputeSplitPreview(
                    state.copy(
                        amountInput = AmountInputBuffer.backspace(state.amountInput),
                        saveError = null
                    )
                )
            )
        }
    }

    fun selectCategory(categoryId: Long) {
        categoryManuallyPicked = true
        _uiState.update {
            withDirtyFlag(
                it.copy(
                    selectedCategoryId = categoryId,
                    autoMatchedCategoryName = null,
                    saveError = null
                )
            )
        }
    }

    fun selectPaymentMethod(method: String) {
        _uiState.update { state ->
            val matchingAccount = state.accounts.firstOrNull {
                AccountTypes.paymentMethodLabelForType(it.type).equals(method, ignoreCase = true)
            }
            withDirtyFlag(
                state.copy(
                    paymentMethod = method,
                    selectedAccountId = matchingAccount?.id ?: state.selectedAccountId
                )
            )
        }
    }

    fun selectAccount(accountId: Long) {
        _uiState.update { state ->
            val acc = state.accounts.firstOrNull { it.id == accountId } ?: return@update state
            val label = AccountTypes.paymentMethodLabelForType(acc.type)
            withDirtyFlag(
                state.copy(
                    selectedAccountId = acc.id,
                    paymentMethod = label
                )
            )
        }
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
        _uiState.update { state ->
            val isNew = state.editingExpenseId == null || state.editingExpenseId <= 0L
            val next = if (isNew && !categoryManuallyPicked) {
                val catInfos = state.categories.map { CategoryInfo(it.id, it.name, it.iconKey, it.colorArgb) }
                val suggestedId = AutoCategoryMatcher.suggestCategoryId(note, catInfos)
                if (suggestedId != null) {
                    val matchedCat = state.categories.firstOrNull { it.id == suggestedId }
                    state.copy(
                        note = note,
                        selectedCategoryId = suggestedId,
                        autoMatchedCategoryName = matchedCat?.name
                    )
                } else {
                    state.copy(note = note, autoMatchedCategoryName = null)
                }
            } else {
                state.copy(note = note)
            }
            withDirtyFlag(next)
        }
    }

    fun setShared(shared: Boolean) {
        _uiState.update { state ->
            val defaultSelected = if (shared && state.selectedPersonIds.isEmpty()) {
                state.people.firstOrNull()?.id?.let { setOf(it) } ?: emptySet()
            } else state.selectedPersonIds
            withDirtyFlag(
                recomputeSplitPreview(
                    state.copy(
                        isShared = shared,
                        selectedPersonIds = defaultSelected,
                        saveError = null
                    )
                )
            )
        }
    }

    fun setPaidBy(personId: Long?) {
        _uiState.update { state ->
            val updatedSelected = if (personId != null) {
                state.selectedPersonIds + personId
            } else state.selectedPersonIds
            withDirtyFlag(
                recomputeSplitPreview(
                    state.copy(
                        paidByPersonId = personId,
                        selectedPersonIds = updatedSelected,
                        saveError = null
                    )
                )
            )
        }
    }

    fun setSplitMode(mode: SplitMode) {
        _uiState.update { state ->
            withDirtyFlag(recomputeSplitPreview(state.copy(splitMode = mode, saveError = null)))
        }
    }

    fun toggleIncludeMe(include: Boolean) {
        _uiState.update { state ->
            withDirtyFlag(recomputeSplitPreview(state.copy(includeMeInSplit = include, saveError = null)))
        }
    }

    fun toggleParticipant(personId: Long) {
        _uiState.update { state ->
            val updated = if (personId in state.selectedPersonIds) {
                state.selectedPersonIds - personId
            } else {
                state.selectedPersonIds + personId
            }
            withDirtyFlag(recomputeSplitPreview(state.copy(selectedPersonIds = updated, saveError = null)))
        }
    }

    fun setExactInput(participantKey: Long, rawValue: String) {
        _uiState.update { state ->
            withDirtyFlag(
                recomputeSplitPreview(
                    state.copy(
                        exactInputsByKey = state.exactInputsByKey + (participantKey to rawValue),
                        saveError = null
                    )
                )
            )
        }
    }

    fun setPercentInput(participantKey: Long, rawValue: String) {
        _uiState.update { state ->
            withDirtyFlag(
                recomputeSplitPreview(
                    state.copy(
                        percentInputsByKey = state.percentInputsByKey + (participantKey to rawValue),
                        saveError = null
                    )
                )
            )
        }
    }

    fun deleteEditingExpense() {
        val id = _uiState.value.editingExpenseId ?: return
        if (id <= 0L) return
        viewModelScope.launch {
            repository.softDeleteExpense(id)
            _uiState.update { it.copy(savedSuccessfully = true) }
        }
    }

    fun save() {
        val state = _uiState.value
        if (state.isSaving) return
        val totalPaise = state.totalAmountPaise
        if (totalPaise <= 0L) {
            _uiState.update { it.copy(saveError = "Enter an amount greater than ₹0.") }
            return
        }
        val categoryId = state.selectedCategoryId
        if (categoryId == null) {
            _uiState.update { it.copy(saveError = "Select a category.") }
            return
        }

        if (state.isShared) {
            val participants = buildParticipants(state)
            if (participants.size < 2) {
                _uiState.update { it.copy(saveError = "Select at least 2 participants for a shared expense.") }
                return
            }
            if (state.splitError != null) {
                _uiState.update { it.copy(saveError = state.splitError) }
                return
            }
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, saveError = null) }
                runCatching {
                    repository.saveSharedExpense(
                        existingId = state.editingExpenseId,
                        totalAmountPaise = totalPaise,
                        categoryId = categoryId,
                        timestampMillis = state.timestampMillis,
                        note = state.note,
                        paymentMethod = state.paymentMethod,
                        paidByPersonId = state.paidByPersonId,
                        splitMode = state.splitMode,
                        participants = participants,
                        advanceRecurringRuleId = recurringRuleId,
                        accountId = state.selectedAccountId
                    )
                }.onSuccess {
                    _uiState.update { it.copy(isSaving = false, savedSuccessfully = true) }
                }.onFailure { err ->
                    _uiState.update { it.copy(isSaving = false, saveError = err.message ?: "Failed to save split.") }
                }
            }
        } else {
            viewModelScope.launch {
                _uiState.update { it.copy(isSaving = true, saveError = null) }
                runCatching {
                    repository.savePersonalExpense(
                        existingId = state.editingExpenseId,
                        amountPaise = totalPaise,
                        categoryId = categoryId,
                        timestampMillis = state.timestampMillis,
                        note = state.note,
                        paymentMethod = state.paymentMethod,
                        advanceRecurringRuleId = recurringRuleId,
                        accountId = state.selectedAccountId
                    )
                }.onSuccess {
                    _uiState.update { it.copy(isSaving = false, savedSuccessfully = true) }
                }.onFailure { err ->
                    _uiState.update { it.copy(isSaving = false, saveError = err.message ?: "Failed to save expense.") }
                }
            }
        }
    }

    private fun buildParticipants(state: AddEditExpenseUiState): List<SplitParticipantInput> {
        val list = mutableListOf<SplitParticipantInput>()
        if (state.includeMeInSplit) {
            val exact = MoneyFormatter.parseRupeeInputToPaise(state.exactInputsByKey[ME_KEY].orEmpty()) ?: 0L
            val bp = SplitCalculator.parsePercentToBasisPoints(state.percentInputsByKey[ME_KEY].orEmpty()) ?: 0
            list.add(SplitParticipantInput(personId = null, exactPaise = exact, percentageBasisPoints = bp))
        }
        state.selectedPersonIds.sorted().forEach { personId ->
            val exact = MoneyFormatter.parseRupeeInputToPaise(state.exactInputsByKey[personId].orEmpty()) ?: 0L
            val bp = SplitCalculator.parsePercentToBasisPoints(state.percentInputsByKey[personId].orEmpty()) ?: 0
            list.add(SplitParticipantInput(personId = personId, exactPaise = exact, percentageBasisPoints = bp))
        }
        return list
    }

    private fun recomputeSplitPreview(state: AddEditExpenseUiState): AddEditExpenseUiState {
        if (!state.isShared || state.totalAmountPaise <= 0L) {
            return state.copy(previewResult = null, splitError = null)
        }
        val participants = buildParticipants(state)
        if (participants.isEmpty()) {
            return state.copy(previewResult = null, splitError = "Select participants to split with.")
        }
        return try {
            val result = SplitCalculator.calculate(
                totalAmountPaise = state.totalAmountPaise,
                mode = state.splitMode,
                participants = participants,
                paidByPersonId = state.paidByPersonId
            )
            state.copy(previewResult = result, splitError = null)
        } catch (e: IllegalArgumentException) {
            state.copy(previewResult = null, splitError = e.message)
        }
    }

    companion object {
        const val ME_KEY = -1L
    }

    class Factory(
        private val repository: LedgerRepository,
        private val existingExpenseId: Long?,
        private val recurringRuleId: Long? = null,
        private val repeatExpenseId: Long? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AddEditExpenseViewModel(
                repository = repository,
                existingExpenseId = existingExpenseId,
                recurringRuleId = recurringRuleId,
                repeatExpenseId = repeatExpenseId
            ) as T
        }
    }
}
