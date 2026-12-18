package com.example.ui.people

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.db.PersonEntity
import com.example.data.db.PersonWithBalance
import com.example.data.repository.LedgerRepository
import com.example.domain.LedgerService
import com.example.domain.NetLedgerSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PeopleUiState(
    val isLoading: Boolean = true,
    val people: List<PersonWithBalance> = emptyList(),
    val summary: NetLedgerSummary = NetLedgerSummary(0L, 0L, 0L)
)

class PeopleViewModel(
    private val repository: LedgerRepository
) : ViewModel() {

    val uiState: StateFlow<PeopleUiState> = repository.observeActivePeopleWithBalances()
        .map { people ->
            val summary = LedgerService.summarizeNetBalances(
                people.associate { it.id to it.balancePaise }
            )
            PeopleUiState(
                isLoading = false,
                people = people,
                summary = summary
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = PeopleUiState()
        )

    fun addPerson(name: String, phoneNote: String, avatarColorArgb: Long) {
        viewModelScope.launch {
            runCatching { repository.addPerson(name, phoneNote, avatarColorArgb) }
        }
    }

    fun updatePerson(person: PersonEntity) {
        viewModelScope.launch {
            runCatching { repository.updatePerson(person) }
        }
    }

    fun archivePerson(personId: Long) {
        viewModelScope.launch {
            repository.archivePerson(personId)
        }
    }

    class Factory(private val repository: LedgerRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PeopleViewModel(repository) as T
        }
    }
}
