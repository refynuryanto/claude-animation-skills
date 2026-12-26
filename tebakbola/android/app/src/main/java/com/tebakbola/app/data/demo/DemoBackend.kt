package com.tebakbola.app.data.demo

import com.tebakbola.app.BuildConfig
import com.tebakbola.app.R
import com.tebakbola.app.core.ServerClock
import com.tebakbola.app.domain.AnswerOutcome
import com.tebakbola.app.domain.AuthRepository
import com.tebakbola.app.domain.AuthState
import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.GameException
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.HistoryItem
import com.tebakbola.app.domain.Leaderboard
import com.tebakbola.app.domain.LeaderboardEntry
import com.tebakbola.app.domain.LeaderboardPeriod
import com.tebakbola.app.domain.League
import com.tebakbola.app.domain.LeagueRow
import com.tebakbola.app.domain.Campaign
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.MatchStatus
import com.tebakbola.app.domain.Prediction
import com.tebakbola.app.domain.Product
import com.tebakbola.app.domain.Profile
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.domain.QuizQuestion
import com.tebakbola.app.domain.QuizResult
import com.tebakbola.app.domain.QuizSession
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.sign
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant
import kotlinx.coroutines.flow.MutableStateFlow

/** Backend tiruan untuk build type `demo`: data di memori, hilang saat aplikasi ditutup. */
class DemoAuth : AuthRepository {
    override val state = MutableStateFlow<AuthState>(AuthState.SignedIn("demo"))
    override suspend fun signInWithGoogle(idToken: String, rawNonce: String) {
        state.value = AuthState.SignedIn("demo")
    }
    override suspend fun signOut() {
        state.value = AuthState.SignedOut
    }
}

private class Question(val text: String, val options: List<String>, val correct: String)

private class DemoQuiz(val id: String, val title: String, val category: String, val questions: List<Question>) {
    var best: Int? = null
    var attempts = 0
    var session: Session? = null
}

private class Session(val id: String, val quiz: DemoQuiz) {
    val order = quiz.questions.shuffled()
    var index = 0
    var servedAt: Instant? = null
    var pausedAt: Instant? = null
    var lifelineIndex: Int? = null
    var eliminated = emptyList<String>()
    var score = 0
    var correct = 0
    var result: QuizResult? = null
}

/** Meniru aturan fungsi SQL di supabase/migrations. */
class DemoGame(private val clock: ServerClock) : GameRepository {
    private val start = clock.now()
    private var username: String? = null
    private var team: String? = null
    private var quizPoints = 0
    private val sessions = mutableMapOf<String, Session>()
    private val quizHistory = mutableMapOf<String, HistoryItem>()
    private val predictions = mutableMapOf<String, Prediction>()

    private val fixtures = listOf(
        // Pertandingan pertama dimulai 2 menit lagi dan selesai semenit kemudian, supaya poinnya bisa dilihat.
        fixture("kilat", "Demo kilat", "Garuda FC", "Macan United", start + 2.minutes),
        fixture("1", "Contoh Liga Indonesia", "Persija Jakarta", "Persib Bandung", start + 1.days),
        fixture("2", "Contoh Liga Indonesia", "Persebaya Surabaya", "Arema FC", start + 2.days),
        fixture("3", "Contoh Liga Eropa", "Barcelona", "Real Madrid", start + 3.days),
    )

    private fun fixture(id: String, league: String, home: String, away: String, kickoff: Instant) =
        Match(id, league, home, awayTeam = away, kickoffTime = kickoff, status = MatchStatus.UPCOMING)

    private val quizzes = listOf(
        DemoQuiz(
            "dunia", "Pemanasan: Piala Dunia", "Sejarah",
            listOf(
                Question("Negara mana juara Piala Dunia 2022?", listOf("Prancis", "Argentina", "Brasil", "Kroasia"), "B"),
                Question("Di negara mana Piala Dunia pertama (1930) digelar?", listOf("Uruguay", "Italia", "Brasil", "Prancis"), "A"),
                Question("Siapa top skor Piala Dunia 2014?", listOf("Lionel Messi", "Thomas Müller", "Neymar", "James Rodríguez"), "D"),
                Question("Negara dengan gelar Piala Dunia putra terbanyak?", listOf("Jerman", "Italia", "Brasil", "Argentina"), "C"),
                Question("Siapa juara Piala Dunia 2010?", listOf("Belanda", "Spanyol", "Jerman", "Uruguay"), "B"),
            ),
        ),
        DemoQuiz(
            "aturan", "Seberapa paham aturan bola?", "Aturan",
            listOf(
                Question("Berapa pemain satu tim di lapangan saat kick-off?", listOf("9", "10", "11", "12"), "C"),
                Question("Berapa jarak titik penalti dari garis gawang?", listOf("9 meter", "11 meter", "12 meter", "16 meter"), "B"),
                Question("Berapa lama satu babak waktu normal?", listOf("45 menit", "40 menit", "30 menit", "50 menit"), "A"),
            ),
        ),
    )

    private fun fail(error: GameError): Nothing = throw GameException(error)

    override suspend fun profile(): Profile? {
        val name = username ?: return null
        val scored = matches().mapNotNull { it.prediction }.filter { it.isCalculated }
        return Profile(
            name, favoriteTeam = team, monthlyPoints = myPoints(), totalPoints = myPoints(),
            rank = board().firstOrNull { it.isMe }?.rank,
            predictionsScored = scored.size, predictionsCorrect = scored.count { it.pointsEarned > 0 },
        )
    }

    override suspend fun createProfile(username: String, favoriteTeam: String?) {
        if (!Regex("[A-Za-z0-9_]{3,20}").matches(username)) fail(GameError.INVALID_USERNAME)
        if (rivals.any { it.first.equals(username, ignoreCase = true) }) fail(GameError.USERNAME_TAKEN)
        this.username = username
        team = favoriteTeam
    }

    override suspend fun history(): List<HistoryItem> =
        (quizHistory.values + matches().filter { it.prediction?.isCalculated == true }.map {
            val guess = it.prediction!!
            HistoryItem(
                HistoryItem.Type.PREDICTION, "${it.homeTeam} vs ${it.awayTeam}",
                "Tebakan ${guess.home}-${guess.away}, hasil ${it.homeScore}-${it.awayScore}",
                guess.pointsEarned, it.kickoffTime,
            )
        }).sortedByDescending { it.at }

    override suspend fun setFcmToken(token: String?) = Unit

    override suspend fun deleteAccount() {
        username = null
        team = null
        quizPoints = 0
        predictions.clear()
        sessions.clear()
        quizHistory.clear()
        quizzes.forEach {
            it.best = null
            it.attempts = 0
            it.session = null
        }
    }

    override suspend fun league(): League {
        val now = clock.now()
        val teams = listOf("Persija Jakarta", "Persib Bandung", "Persebaya Surabaya", "Arema FC", "Bali United", "PSM Makassar")
        return League(
            now, scoresAt = now, tableAt = now, matches = matches().filter { it.leagueName.contains("Indonesia") },
            standings = teams.mapIndexed { i, team ->
                val win = 9 - i
                LeagueRow(i + 1, team, null, 14, win, 3, 11 - win, 24 - i, 10 + i, win * 3 + 3)
            },
        )
    }

    override suspend fun matches(): List<Match> {
        val now = clock.now()
        val doubleUsed = predictions.values.any { it.isDoublePoints }
        return fixtures.map { match ->
            val finished = now >= match.kickoffTime + 1.minutes
            val guess = predictions[match.id]
            match.copy(
                status = when {
                    finished -> MatchStatus.FINISHED
                    now >= match.kickoffTime -> MatchStatus.LIVE
                    else -> MatchStatus.UPCOMING
                },
                homeScore = if (finished) FINAL_HOME else null,
                awayScore = if (finished) FINAL_AWAY else null,
                doubleAvailable = !doubleUsed,
                prediction = if (finished) guess?.copy(isCalculated = true, pointsEarned = points(guess)) else guess,
            )
        }
    }

    private fun points(guess: Prediction): Int {
        val base = when {
            guess.home == FINAL_HOME && guess.away == FINAL_AWAY -> 30
            (guess.home - guess.away).sign == (FINAL_HOME - FINAL_AWAY).sign -> 10
            else -> 0
        }
        return if (guess.isDoublePoints) base * 2 else base
    }

    private fun requireOpen(matchId: String) {
        val match = fixtures.first { it.id == matchId }
        if (!match.isOpen(clock.now())) fail(GameError.MATCH_LOCKED)
    }

    override suspend fun savePrediction(matchId: String, home: Int, away: Int) {
        requireOpen(matchId)
        predictions[matchId] = Prediction(home, away, predictions[matchId]?.isDoublePoints == true)
    }

    override suspend fun activateDoublePoints(matchId: String) {
        requireOpen(matchId)
        val guess = predictions[matchId] ?: fail(GameError.PREDICTION_REQUIRED)
        if (predictions.values.any { it.isDoublePoints }) fail(GameError.DOUBLE_ALREADY_USED)
        predictions[matchId] = guess.copy(isDoublePoints = true)
    }

    override suspend fun quizzes(): List<Quiz> = quizzes.map {
        Quiz(it.id, it.title, it.category, it.questions.size, it.best, it.session != null)
    }

    override suspend fun startQuiz(quizId: String): String {
        val quiz = quizzes.firstOrNull { it.id == quizId } ?: fail(GameError.QUIZ_NOT_FOUND)
        val session = quiz.session ?: Session("$quizId-${quiz.attempts + 1}", quiz).also {
            quiz.session = it
            sessions[it.id] = it
        }
        return session.id
    }

    private fun session(id: String) = sessions[id] ?: fail(GameError.SESSION_NOT_FOUND)

    private fun Session.elapsed() = clock.now() - checkNotNull(servedAt)

    private fun Session.unpause() {
        val paused = pausedAt ?: return
        servedAt = servedAt?.plus((clock.now() - paused).coerceAtMost(3.minutes))
        pausedAt = null
    }

    private fun Session.advance(points: Int) {
        score += points
        if (points > 0) correct++
        index++
        servedAt = null
        eliminated = emptyList()
        if (index < order.size) return
        val awarded = (score - (quiz.best ?: 0)).coerceAtLeast(0)
        val best = maxOf(score, quiz.best ?: 0)
        quizPoints += awarded
        quiz.best = best
        quiz.attempts++
        quiz.session = null
        result = QuizResult(score, correct, order.size, awarded, best)
        quizHistory[quiz.id] = HistoryItem(
            HistoryItem.Type.QUIZ, quiz.title, "Dimainkan ${quiz.attempts} kali", best, clock.now(),
        )
    }

    private fun Session.view() = QuizSession(
        id, index, order.size, score,
        question = order.getOrNull(index)?.let { q ->
            QuizQuestion(
                "$index", q.text, KEYS.zip(q.options).toMap(), eliminated,
                (15.seconds - elapsed()).inWholeMilliseconds.coerceAtLeast(0), lifelineIndex == null,
            )
        },
        result = result,
    )

    override suspend fun nextQuestion(sessionId: String): QuizSession = session(sessionId).run {
        unpause()
        if (servedAt != null && elapsed() > 17.seconds) advance(0)
        if (result == null && servedAt == null) servedAt = clock.now()
        view()
    }

    override suspend fun answer(sessionId: String, questionId: String, option: String?): AnswerOutcome =
        session(sessionId).run {
            if (servedAt == null || questionId != "$index") fail(GameError.QUESTION_MISMATCH)
            unpause()
            val right = option == order[index].correct && elapsed() <= 17.seconds
            val bonus = if (right && elapsed() < 6.seconds && lifelineIndex != index) 5 else 0
            val points = if (right) 10 + bonus else 0
            advance(points)
            AnswerOutcome(right, points, bonus, result != null)
        }

    override suspend fun beginLifeline(sessionId: String) = session(sessionId).run {
        if (servedAt == null || lifelineIndex != null || elapsed() > 17.seconds) fail(GameError.LIFELINE_UNAVAILABLE)
        lifelineIndex = index
        pausedAt = clock.now()
    }

    override suspend fun endLifeline(sessionId: String, rewarded: Boolean): QuizSession = session(sessionId).run {
        if (pausedAt == null) fail(GameError.LIFELINE_UNAVAILABLE)
        if (rewarded) eliminated = (KEYS - order[index].correct).shuffled().take(2)
        unpause()
        view()
    }

    private suspend fun myPoints(): Int =
        quizPoints + matches().sumOf { it.prediction?.pointsEarned ?: 0 }

    private suspend fun board(): List<LeaderboardEntry> {
        val mine = myPoints()
        val players = rivals.map { Triple(it.first, it.second, false) } +
            listOfNotNull(username?.takeIf { mine > 0 }?.let { Triple(it, mine, true) })
        return players.sortedByDescending { it.second }
            .mapIndexed { i, (name, points, me) -> LeaderboardEntry(i + 1, name, points, me) }
    }

    override suspend fun leaderboard(period: LeaderboardPeriod): Leaderboard {
        val now = clock.now()
        val zone = ZoneId.of("Asia/Jakarta")
        val today = now.toJavaInstant().atZone(zone).toLocalDate()
        val end = when (period) {
            LeaderboardPeriod.MONTH -> today.with(TemporalAdjusters.firstDayOfNextMonth())
            LeaderboardPeriod.WEEK -> today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        }
        val entries = board()
        return Leaderboard(
            now, end.atStartOfDay(zone).toInstant().toKotlinInstant(), entries, entries.firstOrNull { it.isMe },
        )
    }

    override suspend fun campaign() = Campaign(
        prizeTitle = "Hadiah bulan ini (contoh)", winnerCount = 1, target = 5000, progress = 3120, unlocked = false,
        terms = "Ini mode demo. Tidak ada hadiah sungguhan, dan lawan di klasemen hanya data contoh.",
        minActiveDays = 15, minActivity = 20, myActiveDays = 11, myActivity = 20, myPoints = 120, myRank = 4,
    )

    override suspend fun products(): List<Product> = listOf(
        "Jersey kandang (contoh)" to "Rp 499.000", "Jersey tandang (contoh)" to "Rp 479.000",
        "Jersey latihan (contoh)" to "Rp 199.000", "Jersey retro (contoh)" to "Rp 349.000",
    ).mapIndexed { i, (title, price) ->
        Product(
            "$i", title, price,
            imageUrl = "android.resource://${BuildConfig.APPLICATION_ID}/${R.drawable.demo_jersey}",
            affiliateUrl = "https://www.google.com/search?q=jersey+bola",
            category = if (i < 2) "Jersey" else "Koleksi lain",
        )
    }

    private companion object {
        const val FINAL_HOME = 2
        const val FINAL_AWAY = 1
        val KEYS = listOf("A", "B", "C", "D")
        val rivals = listOf(
            "sundulan_maut" to 140, "raja_tekel" to 115, "ultras88" to 90, "kiper_santuy" to 70, "gelandang7" to 55,
            "bola_mania" to 40, "si_kapten" to 25, "cadangan_abadi" to 10,
        )
    }
}
