package com.tebakbola.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.MatchStatus
import com.tebakbola.app.domain.Prediction
import com.tebakbola.app.domain.Profile
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.ShowMessages
import com.tebakbola.app.ui.components.toCountdown
import com.tebakbola.app.ui.components.toLocalText
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    ads: AdGate,
    snackbar: SnackbarHostState,
    onProfile: () -> Unit,
    onPlayQuiz: (String) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    ShowMessages(viewModel.messages, snackbar)
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    PullToRefreshBox(state.refreshing, { viewModel.refresh(byUser = true) }, Modifier.fillMaxSize()) {
        LoadContent(state.content, viewModel::refresh) { data ->
            HomeContent(
                data, now, state.busyMatchId, onProfile, onPlayQuiz,
                onSave = viewModel::savePrediction,
                onDouble = { viewModel.activateDouble(it, ads) },
            )
        }
    }
}

@Composable
fun HomeContent(
    data: HomeData,
    now: Instant,
    busyMatchId: String?,
    onProfile: () -> Unit,
    onPlayQuiz: (String) -> Unit,
    onSave: (Match, Int, Int) -> Unit,
    onDouble: (Match) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        data.profile?.let { item { ProfileHeader(it, onProfile) } }
        data.latestQuiz?.let { item { QuizBanner(it) { onPlayQuiz(it.id) } } }
        item { Text("Tebak skor", style = MaterialTheme.typography.titleLarge) }
        if (data.matches.isEmpty()) item { Text("Belum ada pertandingan. Tarik ke bawah untuk memuat ulang.") }
        items(data.matches, key = { it.id }) { match ->
            MatchCard(match, now, busyMatchId, { home, away -> onSave(match, home, away) }, { onDouble(match) })
        }
    }
}

@Composable
private fun ProfileHeader(profile: Profile, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Buka profil", onClick = onClick),
        colors = CardDefaults.cardColors(
            MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary,
        ),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(profile.username, style = MaterialTheme.typography.titleLarge)
                Text("Lihat profil", style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${profile.monthlyPoints} poin", style = MaterialTheme.typography.titleLarge)
                Text(
                    profile.rank?.let { "Peringkat $it bulan ini" } ?: "Belum berperingkat",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun QuizBanner(quiz: Quiz, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.tertiaryContainer),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Kuis terbaru", style = MaterialTheme.typography.labelMedium)
                Text(quiz.title, style = MaterialTheme.typography.titleMedium)
            }
            Button(onClick) { Text(if (quiz.inProgress) "Lanjutkan" else "Main") }
        }
    }
}

@Composable
private fun MatchCard(
    match: Match,
    now: Instant,
    busyMatchId: String?,
    onSave: (Int, Int) -> Unit,
    onDouble: () -> Unit,
) {
    val open = match.isOpen(now)
    val saved = match.prediction
    var home by rememberSaveable(match.id, saved?.home) { mutableIntStateOf(saved?.home ?: 0) }
    var away by rememberSaveable(match.id, saved?.away) { mutableIntStateOf(saved?.away ?: 0) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(match.leagueName, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                Text(statusText(match, now), style = MaterialTheme.typography.labelMedium)
            }
            TeamRow(match.homeTeam, match.homeLogoUrl, if (open) home else match.homeScore, open) { home = it }
            TeamRow(match.awayTeam, match.awayLogoUrl, if (open) away else match.awayScore, open) { away = it }

            if (open) {
                Text(
                    "Kick-off ${match.kickoffTime.toLocalText()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val changed = saved == null || saved.home != home || saved.away != away
                Button(
                    onClick = { onSave(home, away) },
                    enabled = changed && busyMatchId == null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            busyMatchId == match.id -> "Memproses..."
                            saved == null -> "Simpan tebakan"
                            changed -> "Ubah tebakan"
                            else -> "Tebakan tersimpan"
                        },
                    )
                }
                if (saved != null && !saved.isDoublePoints && match.doubleAvailable) {
                    OutlinedButton(
                        onClick = onDouble,
                        enabled = busyMatchId == null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Tonton iklan untuk 2x poin") }
                }
            } else {
                Text(predictionText(saved), style = MaterialTheme.typography.bodyMedium)
            }
            if (saved?.isDoublePoints == true) {
                Text(
                    "2x poin aktif",
                    color = MaterialTheme.colorScheme.tertiary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

private fun statusText(match: Match, now: Instant): String = when {
    match.status == MatchStatus.FINISHED -> "Selesai"
    match.isOpen(now) -> "Tutup ${(match.kickoffTime - now).toCountdown()}"
    match.status == MatchStatus.LIVE -> "Berlangsung"
    else -> "Terkunci"
}

private fun predictionText(prediction: Prediction?): String = when {
    prediction == null -> "Kamu tidak menebak pertandingan ini."
    prediction.isCalculated ->
        "Tebakanmu ${prediction.home}-${prediction.away}: +${prediction.pointsEarned} poin"
    else -> "Tebakanmu ${prediction.home}-${prediction.away}. Menunggu hasil akhir."
}

@Composable
private fun TeamRow(name: String, logoUrl: String?, score: Int?, editable: Boolean, onChange: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (logoUrl != null) AsyncImage(logoUrl, contentDescription = null, Modifier.size(32.dp))
        Text(
            name, Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        val value = score ?: 0
        if (editable) {
            FilledTonalIconButton(
                { onChange(value - 1) }, enabled = value > 0,
                modifier = Modifier.semantics { contentDescription = "Kurangi skor $name" },
            ) { Text("−") }
        }
        Text(
            score?.toString() ?: "-", Modifier.size(width = 32.dp, height = 32.dp),
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        )
        if (editable) {
            FilledTonalIconButton(
                { onChange(value + 1) }, enabled = value < 20,
                modifier = Modifier.semantics { contentDescription = "Tambah skor $name" },
            ) { Text("+") }
        }
    }
}
