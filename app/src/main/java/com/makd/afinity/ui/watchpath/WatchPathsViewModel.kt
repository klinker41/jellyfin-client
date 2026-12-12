package com.makd.afinity.ui.watchpath

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.makd.afinity.data.repository.watchpath.WatchPathFranchise
import com.makd.afinity.data.repository.watchpath.WatchPathRepository
import com.makd.afinity.data.repository.watchpath.WatchPathRules
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import timber.log.Timber

data class WatchPathShelf(val id: String, val franchises: List<WatchPathFranchise>)

data class WatchPathsUiState(
    val shelves: List<WatchPathShelf> = emptyList(),
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
)

@HiltViewModel
class WatchPathsViewModel
@Inject
constructor(private val watchPathRepository: WatchPathRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(WatchPathsUiState())
    val uiState: StateFlow<WatchPathsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        load()
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, hasError = false) }
            try {
                val franchises = watchPathRepository.franchises()
                _uiState.update {
                    it.copy(
                        shelves = shelvesOf(franchises),
                        isLoading = false,
                        hasError = franchises.isEmpty(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to load watch path franchises")
                _uiState.update { it.copy(isLoading = false, hasError = true) }
            }
        }
    }

    fun setHidden(packIds: Set<String>, hidden: Boolean) {
        if (packIds.isEmpty()) return
        _uiState.update { state ->
            state.copy(
                shelves =
                    state.shelves.map { shelf ->
                        shelf.copy(
                            franchises =
                                shelf.franchises.map { franchise ->
                                    if (franchise.pack.id in packIds)
                                        franchise.copy(hidden = hidden)
                                    else franchise
                                },
                        )
                    },
            )
        }
        viewModelScope.launch { watchPathRepository.setHidden(packIds, hidden) }
    }

    private fun shelvesOf(franchises: List<WatchPathFranchise>): List<WatchPathShelf> =
        franchises
            .groupBy { WatchPathRules.shelfOf(it.pack.category) }
            .map { (id, list) -> WatchPathShelf(id, list) }
            .sortedBy { WatchPathRules.shelfRank(it.id) }
}
