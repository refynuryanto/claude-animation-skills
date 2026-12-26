package com.tebakbola.app.domain

import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Profile(
    val username: String,
    @SerialName("avatar_url") val avatarUrl: String? = null,
    @SerialName("favorite_team") val favoriteTeam: String? = null,
    @SerialName("monthly_points") val monthlyPoints: Int,
    @SerialName("total_points") val totalPoints: Int,
    /** Null selama belum punya poin bulan ini. */
    val rank: Int? = null,
    @SerialName("predictions_scored") val predictionsScored: Int,
    @SerialName("predictions_correct") val predictionsCorrect: Int,
) {
    val accuracyPercent: Int?
        get() = if (predictionsScored == 0) null else predictionsCorrect * 100 / predictionsScored
}

@Serializable
data class HistoryItem(
    val type: Type,
    val title: String,
    val detail: String,
    val points: Int,
    val at: Instant,
) {
    enum class Type { PREDICTION, QUIZ }
}

@Serializable
enum class MatchStatus { UPCOMING, LIVE, FINISHED, CANCELLED }

@Serializable
data class Prediction(
    val home: Int,
    val away: Int,
    @SerialName("is_double_points") val isDoublePoints: Boolean = false,
    @SerialName("is_calculated") val isCalculated: Boolean = false,
    @SerialName("points_earned") val pointsEarned: Int = 0,
)

@Serializable
data class Match(
    val id: String,
    @SerialName("league_name") val leagueName: String,
    @SerialName("home_team") val homeTeam: String,
    @SerialName("home_logo_url") val homeLogoUrl: String? = null,
    @SerialName("away_team") val awayTeam: String,
    @SerialName("away_logo_url") val awayLogoUrl: String? = null,
    @SerialName("kickoff_time") val kickoffTime: Instant,
    val status: MatchStatus,
    @SerialName("home_score") val homeScore: Int? = null,
    @SerialName("away_score") val awayScore: Int? = null,
    /** Jatah 2x untuk minggu pertandingan ini belum terpakai. */
    @SerialName("double_available") val doubleAvailable: Boolean = false,
    val prediction: Prediction? = null,
) {
    /** Hanya untuk tampilan; keputusan akhir tetap di server (save_prediction). */
    fun isOpen(serverNow: Instant): Boolean = status == MatchStatus.UPCOMING && serverNow < kickoffTime
}

@Serializable
data class MatchList(
    @SerialName("server_time") val serverTime: Instant,
    val matches: List<Match>,
)

@Serializable
data class LeagueRow(
    val position: Int,
    val team: String,
    @SerialName("logo_url") val logoUrl: String? = null,
    val played: Int,
    val win: Int,
    val draw: Int,
    val loss: Int,
    @SerialName("goals_for") val goalsFor: Int,
    @SerialName("goals_against") val goalsAgainst: Int,
    val points: Int,
)

/** Pertandingan seminggu ke belakang s.d. dua minggu ke depan dan klasemen satu liga. */
@Serializable
data class League(
    @SerialName("server_time") val serverTime: Instant,
    /** Skor terakhir diterima dari penyedia data. */
    @SerialName("scores_at") val scoresAt: Instant? = null,
    @SerialName("table_at") val tableAt: Instant? = null,
    /** False = urutan dihitung sendiri, bisa berbeda dari tabel resmi bila poin sama. */
    val official: Boolean = false,
    val standings: List<LeagueRow>,
    val matches: List<Match>,
) {
    /** Termasuk yang sudah lewat jam kickoff tetapi skornya belum masuk. */
    val live: List<Match> get() = matches.filter {
        it.status == MatchStatus.LIVE || it.status == MatchStatus.UPCOMING && it.kickoffTime <= serverTime
    }
    val upcoming: List<Match> get() = matches.filter { it.isOpen(serverTime) }
    val finished: List<Match> get() = matches.filter { it.status == MatchStatus.FINISHED }.sortedByDescending { it.kickoffTime }
}

@Serializable
data class Quiz(
    val id: String,
    val title: String,
    val category: String? = null,
    @SerialName("question_count") val questionCount: Int,
    /** Null = belum pernah diselesaikan. */
    @SerialName("best_score") val bestScore: Int? = null,
    @SerialName("in_progress") val inProgress: Boolean = false,
) {
    /** Percobaan baru setelah kuis selesai harus dibayar dengan menonton iklan. */
    val needsAdToPlay: Boolean get() = bestScore != null && !inProgress
}

@Serializable
data class QuizQuestion(
    val id: String,
    val text: String,
    val options: Map<String, String>,
    val eliminated: List<String> = emptyList(),
    @SerialName("remaining_ms") val remainingMs: Long,
    @SerialName("lifeline_available") val lifelineAvailable: Boolean,
)

@Serializable
data class QuizResult(
    val score: Int,
    @SerialName("correct_count") val correctCount: Int,
    val total: Int,
    @SerialName("points_awarded") val pointsAwarded: Int,
    @SerialName("best_score") val bestScore: Int,
)

/** Keadaan sesi menurut server: berisi soal aktif, atau hasil bila sudah selesai. */
@Serializable
data class QuizSession(
    @SerialName("session_id") val sessionId: String,
    val index: Int,
    val total: Int,
    val score: Int,
    val question: QuizQuestion? = null,
    val result: QuizResult? = null,
)

@Serializable
data class AnswerOutcome(
    val correct: Boolean,
    val points: Int,
    val bonus: Int,
    val finished: Boolean,
)

enum class LeaderboardPeriod(val key: String) { MONTH("month"), WEEK("week") }

@Serializable
data class LeaderboardEntry(
    val rank: Int,
    val username: String,
    val points: Int,
    @SerialName("is_me") val isMe: Boolean = false,
)

@Serializable
data class Leaderboard(
    @SerialName("server_time") val serverTime: Instant,
    @SerialName("period_end") val periodEnd: Instant,
    val entries: List<LeaderboardEntry>,
    val me: LeaderboardEntry? = null,
)

/** Hadiah bulan ini beserta kemajuan pemain. Iklan tidak memengaruhi satu pun angka di sini. */
@Serializable
data class Campaign(
    @SerialName("prize_title") val prizeTitle: String,
    @SerialName("prize_image_url") val prizeImageUrl: String? = null,
    @SerialName("consolation_title") val consolationTitle: String? = null,
    val terms: String,
    @SerialName("winner_count") val winnerCount: Int,
    /** Tebakan + kuis semua pemain yang dibutuhkan untuk membuka hadiah. */
    val target: Int,
    val progress: Int,
    val unlocked: Boolean,
    @SerialName("min_active_days") val minActiveDays: Int,
    @SerialName("min_activity") val minActivity: Int,
    @SerialName("my_active_days") val myActiveDays: Int,
    @SerialName("my_activity") val myActivity: Int,
    /** Poin tanpa bonus iklan; dasar peringkat hadiah. */
    @SerialName("my_points") val myPoints: Int,
    @SerialName("my_rank") val myRank: Int? = null,
) {
    val qualified: Boolean get() = myActiveDays >= minActiveDays && myActivity >= minActivity
}

@Serializable
data class Product(
    val id: String,
    val title: String,
    @SerialName("price_label") val priceLabel: String,
    @SerialName("image_url") val imageUrl: String,
    @SerialName("affiliate_url") val affiliateUrl: String,
    val category: String = "Lainnya",
)

/** Nama enum = kolom ad_rewards.purpose di database. */
enum class RewardPurpose { DOUBLE_POINTS, RETRY_QUIZ, FIFTY_FIFTY }
