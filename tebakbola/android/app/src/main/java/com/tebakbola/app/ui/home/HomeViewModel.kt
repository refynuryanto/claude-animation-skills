package com.tebakbola.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tebakbola.app.core.Load
import com.tebakbola.app.core.ServerClock
import com.tebakbola.app.core.attempt
import com.tebakbola.app.core.reload
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.Profile
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.domain.RewardPurpose
import com.tebakbola.app.domain.claimReward
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeData(val profile: Profile?, val matches: List<Match>, val latestQuiz: Quiz?)

data class HomeUiState(
    val content: Load<HomeData> = Load.Loading,
    val refreshing: Boolean = false,
    /** Pertandingan yang sedang disimpan atau diaktifkan 2x-nya. */
    val busyMatchId: String? = null,
)

class HomeViewModel(private val game: GameRepository, private val clock: ServerClock) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** Detak tiap detik agar kartu terkunci tepat saat kick-off. */
    val now: StateFlow<Instant> = flow {
        while (true) {
            emit(clock.now())
            delay(1.seconds)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), clock.now())

    fun refresh(byUser: Boolean = false) {
        viewModelScope.launch {
            if (byUser) _state.update { it.copy(refreshing = true) }
            load()
            _state.update { it.copy(refreshing = false) }
        }
    }

    private suspend fun load() {
        val content = reload(_state.value.content) {
            coroutineScope {
                val profile = async { game.profile() }
                val matches = async { game.matches() }
                val quizzes = async { game.quizzes() }
                HomeData(profile.await(), matches.await(), quizzes.await().firstOrNull { !it.needsAdToPlay })
            }
        }
        _state.update { it.copy(content = content) }
    }

    fun savePrediction(match: Match, home: Int, away: Int) = act(match) {
        game.savePrediction(match.id, home, away)
        _messages.send("Tebakan disimpan.")
    }

    fun activateDouble(match: Match, ads: AdGate) = act(match) {
        if (!ads.rewardedReady) {
            _messages.send("Iklan belum tersedia. Coba lagi sebentar lagi.")
        } else if (ads.watchRewarded(RewardPurpose.DOUBLE_POINTS, match.id)) {
            claimReward { game.activateDoublePoints(match.id) }
            _messages.send("2x poin aktif untuk pertandingan ini!")
        }
    }

    private fun act(match: Match, block: suspend () -> Unit) {
        if (_state.value.busyMatchId != null) return
        _state.update { it.copy(busyMatchId = match.id) }
        viewModelScope.launch {
            attempt({ _messages.send(it.message) }, block)
            load()
            _state.update { it.copy(busyMatchId = null) }
        }
    }
}
