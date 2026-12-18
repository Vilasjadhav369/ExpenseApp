package com.example.ui.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.PersonEntity
import com.example.data.repository.LedgerRepository
import com.example.domain.LedgerEntryType
import com.example.domain.LedgerRecord
import com.example.domain.LedgerService
import com.example.domain.RunningLedgerItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PersonDetailUiState(
    val isLoading: Boolean = true,
    val person: PersonEntity? = null,
    val currentBalancePaise: Long = 0L,
    val history: List<RunningLedgerItem> = emptyList()
)

class PersonDetailViewModel(
    private val repository: LedgerRepository,
    private val personId: Long
) : ViewModel() {

    val uiState: StateFlow<PersonDetailUiState> = combine(
        repository.observePerson(personId),
        repository.observePersonLedgerEntries(personId)
    ) { person, entries ->
        val records = entries.map { e ->
            LedgerRecord(
                id = e.id,
                personId = e.personId,
                amountPaise = e.amountPaise,
                entryType = runCatching { LedgerEntryType.valueOf(e.entryType) }
                    .getOrDefault(LedgerEntryType.LENT),
                timestampMillis = e.timestampMillis,
                dueDateMillis = e.dueDateMillis,
                note = e.note,
                sourceTransactionId = e.sourceTransactionId,
                isDeleted = e.isDeleted
            )
        }
        val balance = LedgerService.computeBalance(records)
        val history = LedgerService.computeRunningHistory(records)

        PersonDetailUiState(
            isLoading = false,
            person = person,
            currentBalancePaise = balance,
            history = history
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PersonDetailUiState()
    )

    fun addLent(amountPaise: Long, note: String, timestampMillis: Long, dueDateMillis: Long?) {
        viewModelScope.launch {
            runCatching {
                repository.addLentEntry(
                    personId = personId,
                    amountPaise = amountPaise,
                    note = note,
                    timestampMillis = timestampMillis,
                    dueDateMillis = dueDateMillis
                )
            }
        }
    }

    fun addBorrowed(amountPaise: Long, note: String, timestampMillis: Long, dueDateMillis: Long?) {
        viewModelScope.launch {
            runCatching {
                repository.addBorrowedEntry(
                    personId = personId,
                    amountPaise = amountPaise,
                    note = note,
                    timestampMillis = timestampMillis,
                    dueDateMillis = dueDateMillis
                )
            }
        }
    }

    fun settleUp(amountPaise: Long, note: String, timestampMillis: Long) {
        viewModelScope.launch {
            runCatching {
                repository.settleUp(
                    personId = personId,
                    settleAmountPaise = amountPaise,
                    note = note,
                    timestampMillis = timestampMillis
                )
            }
        }
    }

    fun deleteLedgerEntry(entryId: Long) {
        viewModelScope.launch {
            repository.softDeleteLedgerEntry(entryId)
        }
    }

    fun restoreLedgerEntry(entryId: Long) {
        viewModelScope.launch {
            repository.restoreLedgerEntry(entryId)
        }
    }

    fun updatePerson(name: String, phoneNote: String) {
        val current = uiState.value.person ?: return
        viewModelScope.launch {
            runCatching {
                repository.updatePerson(current.copy(name = name, phoneNote = phoneNote))
            }
        }
    }

    fun archivePerson(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.archivePerson(personId)
            onDone()
        }
    }

    class Factory(
        private val repository: LedgerRepository,
        private val personId: Long
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PersonDetailViewModel(repository, personId) as T
        }
    }
}
