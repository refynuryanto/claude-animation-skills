package com.tebakbola.app.ui.leaderboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tebakbola.app.core.Load
import com.tebakbola.app.core.ServerClock
import com.tebakbola.app.core.attempt
import com.tebakbola.app.core.reload
import com.tebakbola.app.domain.Campaign
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.Leaderboard
import com.tebakbola.app.domain.LeaderboardPeriod
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LeaderboardUiState(
    val period: LeaderboardPeriod = LeaderboardPeriod.MONTH,
    val board: Load<Leaderboard> = Load.Loading,
    val campaign: Campaign? = null,
)

class LeaderboardViewModel(private val game: GameRepository, private val clock: ServerClock) : ViewModel() {
    private val _state = MutableStateFlow(LeaderboardUiState())
    val state: StateFlow<LeaderboardUiState> = _state.asStateFlow()
    private var job: Job? = null

    val now: StateFlow<Instant> = flow {
        while (true) {
            emit(clock.now())
            delay(1.seconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), clock.now())

    fun select(period: LeaderboardPeriod) {
        if (period == _state.value.period) return
        _state.update { it.copy(period = period, board = Load.Loading) }
        refresh()
    }

    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            val board = reload(_state.value.board) { game.leaderboard(_state.value.period) }
            _state.update { it.copy(board = board) }
            // Kartu hadiah hanya pelengkap: gagal memuatnya tidak menutupi klasemen.
            attempt({}) {
                val campaign = game.campaign()
                _state.update { it.copy(campaign = campaign) }
            }
        }
    }
}
