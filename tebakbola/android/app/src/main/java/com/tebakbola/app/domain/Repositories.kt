package com.tebakbola.app.domain

import kotlinx.coroutines.flow.Flow

sealed interface AuthState {
    data object Loading : AuthState
    data object SignedOut : AuthState
    data class SignedIn(val userId: String) : AuthState
}

interface AuthRepository {
    val state: Flow<AuthState>
    suspend fun signInWithGoogle(idToken: String, rawNonce: String)
    suspend fun signOut()
}

/** Semua fungsi melempar [GameException] bila gagal. */
interface GameRepository {
    /** Null bila pengguna belum memilih username. */
    suspend fun profile(): Profile?
    suspend fun createProfile(username: String, favoriteTeam: String?)
    suspend fun history(): List<HistoryItem>
    suspend fun setFcmToken(token: String?)
    suspend fun deleteAccount()

    suspend fun matches(): List<Match>
    suspend fun league(): League
    suspend fun savePrediction(matchId: String, home: Int, away: Int)
    suspend fun activateDoublePoints(matchId: String)

    suspend fun quizzes(): List<Quiz>

    /** Memulai sesi baru atau melanjutkan sesi aktif; mengembalikan ID sesi. */
    suspend fun startQuiz(quizId: String): String
    suspend fun nextQuestion(sessionId: String): QuizSession

    /** [option] null berarti waktu habis. */
    suspend fun answer(sessionId: String, questionId: String, option: String?): AnswerOutcome
    suspend fun beginLifeline(sessionId: String)
    suspend fun endLifeline(sessionId: String, rewarded: Boolean): QuizSession

    suspend fun leaderboard(period: LeaderboardPeriod): Leaderboard
    /** Null bila tidak ada hadiah bulan ini. */
    suspend fun campaign(): Campaign?
    suspend fun products(): List<Product>
}

/** Iklan layar penuh, terikat pada Activity yang sedang tampil. */
interface AdGate {
    val rewardedReady: Boolean

    /** True bila pengguna menonton sampai mendapat reward. */
    suspend fun watchRewarded(purpose: RewardPurpose, targetId: String): Boolean

    /** Langsung kembali bila tidak ada iklan yang siap. */
    suspend fun showInterstitial()
}
