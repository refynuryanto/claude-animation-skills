package com.tebakbola.app.ui.quiz

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tebakbola.app.core.attempt
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.AnswerOutcome
import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.GameException
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.QuizResult
import com.tebakbola.app.domain.QuizSession
import com.tebakbola.app.domain.RewardPurpose
import com.tebakbola.app.domain.claimReward
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val QUESTION_MS = 15_000L
private const val SESSION_ID = "sessionId"

sealed interface QuizPlayState {
    data object Loading : QuizPlayState
    data class Failed(val error: GameError) : QuizPlayState
    data class Playing(
        val session: QuizSession,
        val remainingMs: Long,
        /** Terisi setelah menjawab; tombol jawaban terkunci selama menunggu server. */
        val selected: String? = null,
        val locked: Boolean = false,
        val outcome: AnswerOutcome? = null,
    ) : QuizPlayState

    /** Kuis selesai; interstitial tampil dulu sebelum hasil dibuka. */
    data class Finished(val result: QuizResult, val revealed: Boolean = false, val busy: Boolean = false) : QuizPlayState
}

class QuizPlayViewModel(
    private val quizId: String,
    private val game: GameRepository,
    private val saved: SavedStateHandle,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    private val _state = MutableStateFlow<QuizPlayState>(QuizPlayState.Loading)
    val state: StateFlow<QuizPlayState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private var timer: Job? = null

    init {
        load()
    }

    /** Aman dipanggil kapan saja: server mengembalikan soal yang sedang berjalan beserta sisa waktunya. */
    fun load() {
        timer?.cancel()
        _state.value = QuizPlayState.Loading
        viewModelScope.launch {
            attempt({ _state.value = QuizPlayState.Failed(it) }) {
                val sessionId = saved.get<String>(SESSION_ID)
                    ?: game.startQuiz(quizId).also { saved[SESSION_ID] = it }
                show(game.nextQuestion(sessionId))
            }
        }
    }

    private fun show(session: QuizSession) {
        timer?.cancel()
        val question = session.question
        val result = session.result
        when {
            result != null -> _state.value = QuizPlayState.Finished(result)
            question != null -> {
                _state.value = QuizPlayState.Playing(session, question.remainingMs)
                startTimer(question.remainingMs)
            }
            else -> _state.value = QuizPlayState.Failed(GameError.UNKNOWN)
        }
    }

    private fun startTimer(remainingMs: Long) {
        val deadline = elapsedMs() + remainingMs
        timer = viewModelScope.launch {
            while (true) {
                val left = (deadline - elapsedMs()).coerceAtLeast(0)
                updatePlaying { it.copy(remainingMs = left) }
                if (left == 0L) break
                delay(minOf(left, 100L).milliseconds)
            }
            submit(null)
        }
    }

    fun answer(option: String) {
        timer?.cancel()
        submit(option)
    }

    private fun submit(option: String?) {
        val playing = _state.value as? QuizPlayState.Playing ?: return
        val question = playing.session.question ?: return
        if (playing.locked) return
        updatePlaying { it.copy(selected = option, locked = true) }
        viewModelScope.launch {
            attempt({ if (it == GameError.QUESTION_MISMATCH) load() else _state.value = QuizPlayState.Failed(it) }) {
                val outcome = game.answer(playing.session.sessionId, question.id, option)
                updatePlaying { it.copy(outcome = outcome) }
                delay(1200.milliseconds)
                show(game.nextQuestion(playing.session.sessionId))
            }
        }
    }

    fun useLifeline(ads: AdGate) {
        val playing = _state.value as? QuizPlayState.Playing ?: return
        if (playing.locked || playing.session.question?.lifelineAvailable != true) return
        if (!ads.rewardedReady) {
            _messages.trySend("Iklan belum tersedia. Lanjutkan menjawab.")
            return
        }
        val sessionId = playing.session.sessionId
        timer?.cancel()
        updatePlaying { it.copy(locked = true) }
        viewModelScope.launch {
            attempt({
                _messages.send(it.message)
                load()
            }) {
                game.beginLifeline(sessionId)
                val watched = ads.watchRewarded(RewardPurpose.FIFTY_FIFTY, sessionId)
                show(finishLifeline(sessionId, watched))
            }
        }
    }

    private suspend fun finishLifeline(sessionId: String, watched: Boolean): QuizSession {
        if (!watched) return game.endLifeline(sessionId, rewarded = false)
        return try {
            claimReward { game.endLifeline(sessionId, rewarded = true) }
        } catch (e: GameException) {
            if (e.error != GameError.REWARD_PENDING) throw e
            _messages.send(e.error.message)
            game.endLifeline(sessionId, rewarded = false)
        }
    }

    fun revealResult(ads: AdGate) {
        val finished = _state.value as? QuizPlayState.Finished ?: return
        if (finished.revealed || finished.busy) return
        _state.value = finished.copy(busy = true)
        viewModelScope.launch {
            ads.showInterstitial()
            _state.value = finished.copy(revealed = true)
        }
    }

    fun replay(ads: AdGate) {
        val finished = _state.value as? QuizPlayState.Finished ?: return
        if (finished.busy) return
        _state.value = finished.copy(busy = true)
        viewModelScope.launch {
            var started = false
            attempt({ _messages.send(it.message) }) {
                started = startReplay(quizId, ads, game)
                if (!started) _messages.send(NO_REWARD)
            }
            if (started) {
                saved.remove<String>(SESSION_ID)
                load()
            } else {
                _state.value = finished
            }
        }
    }

    private fun updatePlaying(change: (QuizPlayState.Playing) -> QuizPlayState) =
        _state.update { if (it is QuizPlayState.Playing) change(it) else it }
}
