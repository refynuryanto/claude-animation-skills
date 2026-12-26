package com.tebakbola.app.ui.league

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tebakbola.app.core.Load
import com.tebakbola.app.core.reload
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.League
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LeagueUiState(val league: Load<League> = Load.Loading, val refreshing: Boolean = false)

class LeagueViewModel(private val game: GameRepository) : ViewModel() {
    private val _state = MutableStateFlow(LeagueUiState())
    val state: StateFlow<LeagueUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun refresh(byUser: Boolean = false) {
        if (byUser) _state.update { it.copy(refreshing = true) }
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            val league = reload(_state.value.league) { game.league() }
            _state.value = LeagueUiState(league)
        }
    }
}
