package com.tebakbola.app.ui.quiz

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tebakbola.app.core.Load
import com.tebakbola.app.core.attempt
import com.tebakbola.app.core.reload
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.domain.RewardPurpose
import com.tebakbola.app.domain.claimReward
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class QuizListViewModel(private val game: GameRepository) : ViewModel() {
    private val _quizzes = MutableStateFlow<Load<List<Quiz>>>(Load.Loading)
    val quizzes: StateFlow<Load<List<Quiz>>> = _quizzes.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun refresh() {
        viewModelScope.launch { _quizzes.value = reload(_quizzes.value) { game.quizzes() } }
    }

    /** Sesi baru dibuat di sini; layar permainan lalu melanjutkannya. */
    fun replay(quiz: Quiz, ads: AdGate, onReady: () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            attempt({ _messages.send(it.message) }) {
                if (startReplay(quiz.id, ads, game)) onReady() else _messages.send(NO_REWARD)
            }
            _busy.value = false
        }
    }
}

internal const val NO_REWARD = "Kuis bisa diulang setelah menonton iklan sampai selesai."

/** False bila iklan tidak tersedia atau ditutup sebelum selesai. */
internal suspend fun startReplay(quizId: String, ads: AdGate, game: GameRepository): Boolean {
    if (!ads.watchRewarded(RewardPurpose.RETRY_QUIZ, quizId)) return false
    claimReward { game.startQuiz(quizId) }
    return true
}
