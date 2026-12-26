package com.tebakbola.app.ui.league

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.tebakbola.app.domain.League
import com.tebakbola.app.domain.LeagueRow
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.MatchStatus
import com.tebakbola.app.ui.components.Crest
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.PitchTitle
import com.tebakbola.app.ui.components.toLocalText
import com.tebakbola.app.ui.components.toLocalTime
import com.tebakbola.app.ui.theme.ScoreStyle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeagueScreen(viewModel: LeagueViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Selama tab ini terlihat, skor dimuat ulang tiap menit.
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.refresh()
                delay(60.seconds)
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        PitchTitle("Liga 1", "Skor berjalan dan klasemen klub")
        PullToRefreshBox(state.refreshing, { viewModel.refresh(byUser = true) }, Modifier.weight(1f)) {
            LoadContent(state.league, viewModel::refresh) { LeagueContent(it) }
        }
    }
}

@Composable
fun LeagueContent(league: League) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (league.live.isNotEmpty()) {
            // Waktu dari sebelum kickoff bukan tentang pertandingan yang sedang berjalan.
            val checked = league.scoresAt?.takeIf { at -> at > league.live.minOf { it.kickoffTime } }
            item { SectionTitle("Sedang berlangsung", checked?.let { "Skor diperbarui pukul ${it.toLocalTime()}, jeda 10-30 menit" }) }
            matches(league.live, waiting = true)
        }
        item {
            SectionTitle("Klasemen", league.tableAt?.takeIf { league.standings.isNotEmpty() }?.let { "Diperbarui ${it.toLocalText()}" })
        }
        item { if (league.standings.isEmpty()) Text("Klasemen belum tersedia.") else StandingsTable(league) }
        if (league.upcoming.isNotEmpty()) {
            item { SectionTitle("Berikutnya", "Tebak skornya di Beranda") }
            matches(league.upcoming)
        }
        if (league.finished.isNotEmpty()) {
            item { SectionTitle("Hasil terakhir") }
            matches(league.finished)
        }
    }
}

/** [waiting]: sudah lewat jam kickoff, jadi yang belum berskor sedang ditunggu. */
private fun LazyListScope.matches(matches: List<Match>, waiting: Boolean = false) =
    items(matches, key = { it.id }) { MatchRow(it, waiting) }

@Composable
private fun SectionTitle(title: String, note: String? = null) {
    Column(Modifier.padding(top = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MatchRow(match: Match, waiting: Boolean) {
    val live = match.status == MatchStatus.LIVE
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TeamLine(match.homeTeam, match.homeLogoUrl, match.homeScore)
                TeamLine(match.awayTeam, match.awayLogoUrl, match.awayScore)
            }
            Text(
                when {
                    live -> "Berlangsung"
                    waiting -> "Menunggu\nskor"
                    else -> match.kickoffTime.toLocalText().replace(", ", ",\n")
                },
                Modifier.clip(MaterialTheme.shapes.small).background(if (live) Color(0xFFC62828) else Color.Transparent)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                color = if (live) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun TeamLine(team: String, logoUrl: String?, score: Int?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Crest(team, logoUrl, 24.dp)
        Text(team, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (score != null) Text("$score", style = ScoreStyle.copy(fontSize = 22.sp, lineHeight = 24.sp))
    }
}

@Composable
private fun StandingsTable(league: League) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            TableLine("#", "Klub", listOf("Main", "M", "S", "K", "SG", "Poin"), Modifier.clearAndSetSemantics {}, header = true)
            league.standings.forEach { row ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                TableLine(
                    "${row.position}", row.team, row.cells(), Modifier.clearAndSetSemantics { contentDescription = row.spoken() },
                ) { Crest(row.team, row.logoUrl, 24.dp) }
            }
        }
    }
    Text(
        "M menang, S seri, K kalah, SG selisih gol." +
            if (league.official) "" else " Urutan tim dengan poin sama bisa berbeda dari tabel resmi.",
        Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val cellWidths = listOf(34.dp, 22.dp, 22.dp, 22.dp, 36.dp, 34.dp)

@Composable
private fun TableLine(
    position: String,
    team: String,
    cells: List<String>,
    modifier: Modifier,
    header: Boolean = false,
    crest: (@Composable () -> Unit)? = null,
) {
    val style = if (header) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(position, Modifier.width(24.dp), style = style, maxLines = 1)
        crest?.invoke()
        Text(
            team, Modifier.weight(1f).padding(start = if (header) 0.dp else 6.dp, end = 4.dp),
            style = if (header) style else MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        cells.forEachIndexed { i, cell ->
            Text(
                cell, Modifier.width(cellWidths[i]), textAlign = TextAlign.End, maxLines = 1, softWrap = false,
                style = if (!header && i == cells.lastIndex) MaterialTheme.typography.titleSmall else style,
            )
        }
    }
}

private fun LeagueRow.goalDifference(): String = (goalsFor - goalsAgainst).let { if (it > 0) "+$it" else "$it" }

private fun LeagueRow.cells() = listOf("$played", "$win", "$draw", "$loss", goalDifference(), "$points")

private fun LeagueRow.spoken() =
    "Peringkat $position, $team, $points poin, main $played, menang $win, seri $draw, kalah $loss, selisih gol ${goalDifference()}"
