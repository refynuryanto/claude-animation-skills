package com.tebakbola.app

import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.AnswerOutcome
import com.tebakbola.app.domain.Campaign
import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.GameException
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.HistoryItem
import com.tebakbola.app.domain.Leaderboard
import com.tebakbola.app.domain.LeaderboardPeriod
import com.tebakbola.app.domain.League
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.Product
import com.tebakbola.app.domain.Profile
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.domain.QuizQuestion
import com.tebakbola.app.domain.QuizResult
import com.tebakbola.app.domain.QuizSession
import com.tebakbola.app.domain.RewardPurpose

/** Kuis dua soal; jawaban benar selalu "A". */
class FakeGame : GameRepository {
    val answers = mutableListOf<String?>()
    val calls = mutableListOf<String>()
    var index = 0
    var pendingRewards = 0
    var failNext: GameError? = null
    private var eliminated = emptyList<String>()
    private var lifelineUsed = false

    private fun view() = QuizSession(
        "s", index, 2, 0,
        question = if (index < 2) {
            QuizQuestion("q$index", "Soal", mapOf("A" to "a", "B" to "b", "C" to "c", "D" to "d"),
                eliminated, 15_000, !lifelineUsed)
        } else null,
        result = if (index >= 2) QuizResult(20, 2, 2, 20, 20) else null,
    )

    override suspend fun startQuiz(quizId: String): String {
        calls += "start"
        return "s"
    }

    override suspend fun nextQuestion(sessionId: String): QuizSession = view()

    override suspend fun answer(sessionId: String, questionId: String, option: String?): AnswerOutcome {
        failNext?.let {
            failNext = null
            throw GameException(it)
        }
        answers += option
        index++
        return AnswerOutcome(option == "A", 10, 0, index >= 2)
    }

    override suspend fun beginLifeline(sessionId: String) {
        lifelineUsed = true
        calls += "begin"
    }

    override suspend fun endLifeline(sessionId: String, rewarded: Boolean): QuizSession {
        calls += "end:$rewarded"
        if (rewarded) {
            if (pendingRewards-- > 0) throw GameException(GameError.REWARD_PENDING)
            eliminated = listOf("B", "C")
        }
        return view()
    }

    override suspend fun profile(): Profile? = null
    override suspend fun createProfile(username: String, favoriteTeam: String?) = Unit
    override suspend fun history(): List<HistoryItem> = emptyList()
    override suspend fun setFcmToken(token: String?) = Unit
    override suspend fun deleteAccount() = Unit
    override suspend fun matches(): List<Match> = emptyList()
    override suspend fun league(): League = error("tidak dipakai")
    override suspend fun savePrediction(matchId: String, home: Int, away: Int) = Unit
    override suspend fun activateDoublePoints(matchId: String) = Unit
    override suspend fun quizzes(): List<Quiz> = emptyList()
    override suspend fun leaderboard(period: LeaderboardPeriod): Leaderboard = error("tidak dipakai")
    override suspend fun campaign(): Campaign? = null
    override suspend fun products(): List<Product> = emptyList()
}

class FakeAds(override val rewardedReady: Boolean = true, private val watched: Boolean = true) : AdGate {
    var interstitials = 0
    override suspend fun watchRewarded(purpose: RewardPurpose, targetId: String) = rewardedReady && watched
    override suspend fun showInterstitial() {
        interstitials++
    }
}
