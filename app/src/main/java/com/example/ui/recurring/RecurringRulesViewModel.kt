package com.example.ui.recurring

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.backup.RecurringReminderWorker
import com.example.data.db.CategoryEntity
import com.example.data.db.RecurringRuleEntity
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.DueStatus
import com.example.domain.MoneyReceivedSource
import com.example.domain.RecurringCadence
import com.example.domain.RecurringRuleType
import com.example.domain.RecurringScheduleEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RecurringRuleDisplayItem(
    val entity: RecurringRuleEntity,
    val ruleType: RecurringRuleType,
    val cadence: RecurringCadence,
    val dueStatus: DueStatus,
    val categoryName: String?,
    val categoryIconKey: String?,
    val categoryColorArgb: Long?,
    val incomeSource: MoneyReceivedSource?
)

data class RecurringRulesUiState(
    val isLoading: Boolean = true,
    val expenseRules: List<RecurringRuleDisplayItem> = emptyList(),
    val allowanceRules: List<RecurringRuleDisplayItem> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val remindersNotificationEnabled: Boolean = false,
    val feedbackMessage: String? = null
)

class RecurringRulesViewModel(
    private val appContext: Context,
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val feedbackFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<RecurringRulesUiState> = combine(
        repository.observeAllRecurringRules(),
        repository.observeActiveCategories(),
        preferencesRepository.preferencesFlow,
        feedbackFlow
    ) { rules, categories, prefs, feedback ->
        val now = System.currentTimeMillis()
        val categoryMap = categories.associateBy { it.id }

        val mapped = rules.map { rule ->
            val type = RecurringRuleType.fromStorage(rule.ruleType)
            val cadence = RecurringCadence.fromStorage(rule.cadence)
            val cat = rule.categoryId?.let { categoryMap[it] }
            RecurringRuleDisplayItem(
                entity = rule,
                ruleType = type,
                cadence = cadence,
                dueStatus = RecurringScheduleEngine.evaluateDueStatus(rule.nextDueMillis, now),
                categoryName = cat?.name,
                categoryIconKey = cat?.iconKey,
                categoryColorArgb = cat?.colorArgb,
                incomeSource = if (type == RecurringRuleType.MONEY_RECEIVED) {
                    MoneyReceivedSource.fromStorage(rule.incomeSource)
                } else null
            )
        }

        RecurringRulesUiState(
            isLoading = false,
            expenseRules = mapped.filter { it.ruleType == RecurringRuleType.EXPENSE },
            allowanceRules = mapped.filter { it.ruleType == RecurringRuleType.MONEY_RECEIVED },
            categories = categories,
            remindersNotificationEnabled = prefs.recurringRemindersEnabled,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RecurringRulesUiState()
    )

    fun clearFeedback() {
        feedbackFlow.value = null
    }

    fun saveRule(
        existingId: Long?,
        ruleType: RecurringRuleType,
        title: String,
        amountPaise: Long,
        categoryId: Long?,
        incomeSource: MoneyReceivedSource?,
        paymentMethod: String,
        cadence: RecurringCadence,
        dayOfMonth: Int?,
        dayOfWeek: Int?,
        note: String,
        isActive: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                val nextDue = RecurringScheduleEngine.computeInitialNextDueMillis(
                    cadence = cadence,
                    dayOfMonth = dayOfMonth,
                    dayOfWeek = dayOfWeek,
                    referenceMillis = System.currentTimeMillis()
                )
                repository.saveRecurringRule(
                    existingId = existingId,
                    ruleType = ruleType,
                    title = title,
                    amountPaise = amountPaise,
                    categoryId = categoryId,
                    incomeSource = incomeSource,
                    paymentMethod = paymentMethod,
                    cadence = cadence,
                    dayOfMonth = dayOfMonth,
                    dayOfWeek = dayOfWeek,
                    nextDueMillis = nextDue,
                    note = note,
                    isActive = isActive
                )
            }.onSuccess {
                feedbackFlow.value = if (existingId != null) "Reminder updated." else "Reminder saved."
            }.onFailure { err ->
                feedbackFlow.value = err.message ?: "Could not save reminder."
            }
        }
    }

    fun setRuleActive(ruleId: Long, active: Boolean) {
        viewModelScope.launch {
            repository.setRecurringRuleActive(ruleId, active)
        }
    }

    fun deleteRule(ruleId: Long) {
        viewModelScope.launch {
            repository.deleteRecurringRule(ruleId)
            feedbackFlow.value = "Reminder deleted."
        }
    }

    fun logRuleNow(ruleId: Long, title: String) {
        viewModelScope.launch {
            val created = repository.logDueRecurringRuleNow(ruleId)
            feedbackFlow.value = if (created != null) {
                "Logged \"$title\" and scheduled next cycle."
            } else {
                "Could not log \"$title\"."
            }
        }
    }

    fun skipRule(ruleId: Long, title: String) {
        viewModelScope.launch {
            repository.skipDueRecurringRule(ruleId)
            feedbackFlow.value = "Skipped \"$title\" to next cycle."
        }
    }

    fun setRemindersNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setRecurringRemindersEnabled(enabled)
            if (enabled) {
                RecurringReminderWorker.scheduleDaily(appContext)
                feedbackFlow.value = "Daily recurring & allowance reminders enabled."
            } else {
                RecurringReminderWorker.cancelDaily(appContext)
                feedbackFlow.value = "Daily reminder notifications paused. In-app banners remain active."
            }
        }
    }

    class Factory(
        private val appContext: Context,
        private val repository: LedgerRepository,
        private val preferencesRepository: PreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RecurringRulesViewModel(appContext, repository, preferencesRepository) as T
        }
    }
}
