package com.tebakbola.app.ui.leaderboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tebakbola.app.ads.BannerAd
import com.tebakbola.app.domain.Leaderboard
import com.tebakbola.app.domain.LeaderboardEntry
import com.tebakbola.app.domain.LeaderboardPeriod
import com.tebakbola.app.domain.Prize
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.toCountdown
import kotlin.time.Instant

@Composable
fun LeaderboardScreen(viewModel: LeaderboardViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(state.period.ordinal) {
            LeaderboardPeriod.entries.forEach { period ->
                Tab(
                    selected = period == state.period,
                    onClick = { viewModel.select(period) },
                    text = { Text(if (period == LeaderboardPeriod.MONTH) "Bulan ini" else "Minggu ini") },
                )
            }
        }
        LoadContent(state.board, viewModel::refresh, Modifier.weight(1f)) { board ->
            LeaderboardContent(board, state.prize, now, Modifier.weight(1f))
        }
        BannerAd()
    }
}

@Composable
fun LeaderboardContent(board: Leaderboard, prize: Prize?, now: Instant, modifier: Modifier = Modifier) {
    Column(modifier) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (prize != null) item { PrizeCard(prize) }
            item {
                Text(
                    "Reset dalam ${(board.periodEnd - now).toCountdown()}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (board.entries.isEmpty()) {
                item { Text("Belum ada poin di periode ini. Jadilah yang pertama!") }
            } else {
                item { Podium(board.entries.take(3)) }
            }
            items(board.entries.drop(3), key = { it.rank }) { EntryRow(it) }
        }
        Surface(tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
            val me = board.me
            Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (me != null) EntryRow(me) else Text("Kamu belum punya poin di periode ini.", Modifier.padding(12.dp))
            }
        }
    }
}

@Composable
private fun PrizeCard(prize: Prize) {
    var showTerms by rememberSaveable { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp)) {
            Text(prize.title, style = MaterialTheme.typography.titleMedium)
            Text(prize.description)
            TextButton({ showTerms = true }) { Text("Syarat & ketentuan") }
        }
    }
    if (showTerms) {
        AlertDialog(
            onDismissRequest = { showTerms = false },
            confirmButton = { TextButton({ showTerms = false }) { Text("Tutup") } },
            title = { Text("Syarat & ketentuan") },
            text = { Text(prize.terms, Modifier.verticalScroll(rememberScrollState())) },
        )
    }
}

@Composable
private fun Podium(top: List<LeaderboardEntry>) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        PodiumStep(top.getOrNull(1), 84.dp, Modifier.weight(1f))
        PodiumStep(top.getOrNull(0), 116.dp, Modifier.weight(1f))
        PodiumStep(top.getOrNull(2), 64.dp, Modifier.weight(1f))
    }
}

@Composable
private fun PodiumStep(entry: LeaderboardEntry?, height: Dp, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (entry == null) return@Column
        val champion = entry.rank == 1
        Text(
            entry.username, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (entry.isMe) FontWeight.Bold else null,
        )
        Text("${entry.points}", style = MaterialTheme.typography.titleMedium)
        Surface(
            Modifier.fillMaxWidth().height(height).padding(top = 4.dp),
            shape = MaterialTheme.shapes.medium,
            color = if (champion) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("${entry.rank}", style = MaterialTheme.typography.headlineLarge)
            }
        }
    }
}

@Composable
private fun EntryRow(entry: LeaderboardEntry) {
    val weight = if (entry.isMe) FontWeight.Bold else null
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${entry.rank}", Modifier.width(48.dp), fontWeight = weight)
        Text(
            if (entry.isMe) "${entry.username} (kamu)" else entry.username,
            Modifier.weight(1f), fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text("${entry.points} poin", fontWeight = weight)
    }
}
