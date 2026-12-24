package com.tebakbola.app.data

import com.tebakbola.app.core.ServerClock
import com.tebakbola.app.domain.AnswerOutcome
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.HistoryItem
import com.tebakbola.app.domain.Leaderboard
import com.tebakbola.app.domain.LeaderboardPeriod
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.MatchList
import com.tebakbola.app.domain.Prize
import com.tebakbola.app.domain.Product
import com.tebakbola.app.domain.Profile
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.domain.QuizSession
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import java.time.ZoneId
import kotlin.time.toJavaInstant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private val WIB = ZoneId.of("Asia/Jakarta")

class SupabaseGameRepository(
    private val client: SupabaseClient,
    private val clock: ServerClock,
) : GameRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun call(name: String, params: JsonObjectBuilder.() -> Unit = {}): String = guarded {
        client.postgrest.rpc(name, buildJsonObject(params)).data
    }

    private suspend inline fun <reified T> fetch(
        name: String,
        noinline params: JsonObjectBuilder.() -> Unit = {},
    ): T {
        val body = call(name, params)
        return guarded { json.decodeFromString<T>(body) }
    }

    override suspend fun profile(): Profile? = fetch("get_my_profile")

    override suspend fun createProfile(username: String, favoriteTeam: String?) {
        call("create_profile") {
            put("p_username", username)
            put("p_favorite_team", favoriteTeam)
        }
    }

    override suspend fun history(): List<HistoryItem> = fetch("get_my_history")

    override suspend fun setFcmToken(token: String?) {
        call("set_fcm_token") { put("p_token", token) }
    }

    override suspend fun deleteAccount() {
        call("delete_my_account")
    }

    override suspend fun matches(): List<Match> {
        val list: MatchList = fetch("get_matches")
        clock.sync(list.serverTime)
        return list.matches
    }

    override suspend fun savePrediction(matchId: String, home: Int, away: Int) {
        call("save_prediction") {
            put("p_match_id", matchId)
            put("p_home", home)
            put("p_away", away)
        }
    }

    override suspend fun activateDoublePoints(matchId: String) {
        call("activate_double_points") { put("p_match_id", matchId) }
    }

    override suspend fun quizzes(): List<Quiz> = fetch("get_quizzes")

    override suspend fun startQuiz(quizId: String): String = fetch("start_quiz") { put("p_quiz_id", quizId) }

    override suspend fun nextQuestion(sessionId: String): QuizSession =
        fetch("next_question") { put("p_session_id", sessionId) }

    override suspend fun answer(sessionId: String, questionId: String, option: String?): AnswerOutcome =
        fetch("answer_question") {
            put("p_session_id", sessionId)
            put("p_question_id", questionId)
            put("p_option", option)
        }

    override suspend fun beginLifeline(sessionId: String) {
        call("begin_lifeline") { put("p_session_id", sessionId) }
    }

    override suspend fun endLifeline(sessionId: String, rewarded: Boolean): QuizSession =
        fetch("end_lifeline") {
            put("p_session_id", sessionId)
            put("p_rewarded", rewarded)
        }

    override suspend fun leaderboard(period: LeaderboardPeriod): Leaderboard {
        val board: Leaderboard = fetch("get_leaderboard") { put("p_period", period.key) }
        clock.sync(board.serverTime)
        return board
    }

    override suspend fun currentPrize(): Prize? = guarded {
        val month = clock.now().toJavaInstant().atZone(WIB).toLocalDate().withDayOfMonth(1)
        val body = client.postgrest.from("monthly_prizes")
            .select { filter { eq("month", month.toString()) } }.data
        json.decodeFromString<List<Prize>>(body).firstOrNull()
    }

    override suspend fun products(): List<Product> = guarded {
        val body = client.postgrest.from("affiliate_products")
            .select { order("created_at", Order.DESCENDING) }.data
        json.decodeFromString<List<Product>>(body)
    }
}
