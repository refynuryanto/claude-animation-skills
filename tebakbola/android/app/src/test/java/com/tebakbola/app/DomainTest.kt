package com.tebakbola.app

import com.tebakbola.app.core.ServerClock
import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.MatchList
import com.tebakbola.app.domain.MatchStatus
import com.tebakbola.app.domain.suggestUsername
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainTest {
    @Test fun `jam server tidak bergantung jam perangkat`() {
        var elapsed = 5_000L
        val clock = ServerClock { elapsed }
        val server = Instant.parse("2030-01-01T00:00:00Z")
        clock.sync(server)
        elapsed += 10_000
        assertEquals(server + 10.seconds, clock.now())
    }

    @Test fun `tebakan tertutup tepat saat kickoff`() {
        val kickoff = Instant.parse("2030-01-01T12:00:00Z")
        val match = Match("1", "L", "H", awayTeam = "A", kickoffTime = kickoff, status = MatchStatus.UPCOMING)
        assertTrue(match.isOpen(kickoff - 1.seconds))
        assertFalse(match.isOpen(kickoff))
        assertFalse(match.copy(status = MatchStatus.LIVE).isOpen(kickoff - 1.seconds))
    }

    @Test fun `usulan username selalu diterima server`() {
        val valid = Regex("^[A-Za-z0-9_]{3,20}$")
        repeat(2_000) { seed -> suggestUsername(Random(seed)).let { assertTrue(it, valid.matches(it)) } }
    }

    @Test fun `kode error server dikenali`() {
        assertEquals(GameError.MATCH_LOCKED, GameError.fromServerMessage("MATCH_LOCKED\nURL: https://x"))
        assertEquals(GameError.UNKNOWN, GameError.fromServerMessage("permission denied"))
        assertEquals(GameError.UNKNOWN, GameError.fromServerMessage(null))
    }

    /** Format waktu jsonb PostgreSQL (mikrodetik, offset +00:00) harus terbaca. */
    @Test fun `membaca jawaban get_matches`() {
        val list = Json.decodeFromString<MatchList>(
            """{"server_time":"2026-12-24T01:02:03.123456+00:00","matches":[{"id":"m","league_name":"L",
            "home_team":"H","home_logo_url":null,"away_team":"A","away_logo_url":null,
            "kickoff_time":"2026-12-25T12:00:00+00:00","status":"UPCOMING","home_score":null,"away_score":null,
            "double_available":true,"prediction":{"home":2,"away":1,"is_double_points":true,
            "is_calculated":false,"points_earned":0}}]}""",
        )
        assertEquals(2, list.matches.single().prediction!!.home)
    }
}
