package com.tebakbola.app

import com.tebakbola.app.domain.League
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.MatchStatus
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class LeagueTest {
    private val now = Instant.parse("2026-12-26T12:00:00Z")
    private fun match(id: String, minutesFromNow: Int, status: MatchStatus) = Match(
        id, "Liga 1", "A", awayTeam = "B", kickoffTime = now + minutesFromNow.minutes, status = status,
    )

    @Test
    fun `pertandingan dibagi menurut keadaannya`() {
        val league = League(
            now, standings = emptyList(),
            matches = listOf(
                match("lama", -3000, MatchStatus.FINISHED), match("baru", -200, MatchStatus.FINISHED),
                match("main", -30, MatchStatus.LIVE), match("belum masuk", -2, MatchStatus.UPCOMING),
                match("nanti", 60, MatchStatus.UPCOMING),
            ),
        )
        assertEquals(listOf("main", "belum masuk"), league.live.map { it.id })
        assertEquals(listOf("nanti"), league.upcoming.map { it.id })
        assertEquals(listOf("baru", "lama"), league.finished.map { it.id })
    }
}
