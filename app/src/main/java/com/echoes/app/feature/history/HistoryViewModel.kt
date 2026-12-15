package com.echoes.app.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.echoes.app.core.data.SessionRepository
import com.echoes.app.core.model.SessionSummary
import com.echoes.app.core.model.SortOrder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HistoryUiState(
    val items: List<SessionSummary> = emptyList(),
    val query: String = "",
    val sort: SortOrder = SortOrder.NEWEST,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val repository: SessionRepository,
    activeSessionId: StateFlow<String?>,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val sort = MutableStateFlow(SortOrder.NEWEST)

    val state = combine(query, sort) { currentQuery, currentSort ->
        currentQuery to currentSort
    }.flatMapLatest { (currentQuery, currentSort) ->
        combine(
            repository.observeSessions(currentQuery, currentSort),
            activeSessionId,
        ) { items, activeId ->
            HistoryUiState(
                items = items.filter { it.id != activeId },
                query = currentQuery,
                sort = currentSort,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HistoryUiState(),
    )

    fun setQuery(value: String) {
        query.value = value
    }

    fun toggleSort() {
        sort.value = if (sort.value == SortOrder.NEWEST) SortOrder.OLDEST else SortOrder.NEWEST
    }

    fun rename(id: String, title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repository.rename(id, title.trim()) }
    }

    fun delete(id: String) {
        viewModelScope.launch { repository.trash(id) }
    }

    companion object {
        fun factory(
            repository: SessionRepository,
            activeSessionId: StateFlow<String?>,
        ) = viewModelFactory {
            initializer { HistoryViewModel(repository, activeSessionId) }
        }
    }
}
