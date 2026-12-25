package com.tebakbola.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tebakbola.app.R
import com.tebakbola.app.core.dataOrNull
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.Match
import com.tebakbola.app.domain.MatchStatus
import com.tebakbola.app.domain.Prediction
import com.tebakbola.app.domain.Profile
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.ui.components.Avatar
import com.tebakbola.app.ui.components.Crest
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.PitchHeader
import com.tebakbola.app.ui.components.ShowMessages
import com.tebakbola.app.ui.components.crestColor
import com.tebakbola.app.ui.components.toCountdown
import com.tebakbola.app.ui.components.toLocalText
import com.tebakbola.app.ui.theme.Brand
import com.tebakbola.app.ui.theme.ScoreStyle
import kotlin.time.Duration.Companion.hours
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

    Column(Modifier.fillMaxSize()) {
        HomeHeader(state.content.dataOrNull()?.profile, onProfile)
        PullToRefreshBox(state.refreshing, { viewModel.refresh(byUser = true) }, Modifier.weight(1f)) {
            LoadContent(state.content, viewModel::refresh) { data ->
                HomeContent(
                    data, now, state.busyMatchId, onPlayQuiz,
                    onSave = viewModel::savePrediction,
                    onDouble = { viewModel.activateDouble(it, ads) },
                )
            }
        }
    }
}

@Composable
fun HomeHeader(profile: Profile?, onProfile: () -> Unit) {
    PitchHeader {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SLW Skor", Modifier.weight(1f),
                color = Brand.Lime, style = MaterialTheme.typography.headlineMedium,
            )
            if (profile != null) {
                Row(
                    Modifier.clip(MaterialTheme.shapes.medium)
                        .clickable(onClickLabel = "Buka profil", onClick = onProfile).padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(profile.username, style = MaterialTheme.typography.titleSmall)
                    Avatar(profile.username)
                }
            }
        }
        if (profile != null) {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                HeaderStat("${profile.monthlyPoints}", "poin bulan ini")
                HeaderStat(profile.rank?.let { "#$it" } ?: "–", "peringkat")
            }
        }
    }
}

@Composable
private fun HeaderStat(value: String, label: String) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(value, Modifier.alignByBaseline(), style = ScoreStyle)
        Text(label, Modifier.alignByBaseline(), color = Brand.OnPitchMuted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun HomeContent(
    data: HomeData,
    now: Instant,
    busyMatchId: String?,
    onPlayQuiz: (String) -> Unit,
    onSave: (Match, Int, Int) -> Unit,
    onDouble: (Match) -> Unit,
) {
    val leagues = remember(data.matches) { data.matches.map { it.leagueName }.distinct().sorted() }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val league = picked?.takeIf { it in leagues }
    val matches = data.matches.filter { league == null || it.leagueName == league }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        data.latestQuiz?.let { item { QuizBanner(it) { onPlayQuiz(it.id) } } }
        item { Text("Pertandingan", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge) }
        if (data.matches.isEmpty()) item { Text("Belum ada pertandingan. Tarik ke bawah untuk memuat ulang.") }
        if (leagues.size > 1) item { LeagueFilter(leagues, league) { picked = it } }
        items(matches, key = { it.id }) { match ->
            MatchCard(match, now, busyMatchId, { home, away -> onSave(match, home, away) }, { onDouble(match) })
        }
    }
}

@Composable
private fun LeagueFilter(leagues: List<String>, selected: String?, onSelect: (String?) -> Unit) {
    // Dilebarkan melewati padding daftar agar bisa digeser sampai tepi layar.
    LazyRow(
        Modifier.layout { measurable, constraints ->
            val bleed = 16.dp.roundToPx()
            val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + bleed * 2))
            layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
        },
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(listOf<String?>(null) + leagues) { league ->
            FilterChip(
                selected = league == selected,
                onClick = { onSelect(league) },
                label = { Text(league ?: "Semua") },
            )
        }
    }
}

@Composable
private fun QuizBanner(quiz: Quiz, onClick: () -> Unit) {
    Card(
        onClick, Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(Brand.Lime, Brand.Ink),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_quiz), contentDescription = null, Modifier.size(36.dp))
            Column(Modifier.weight(1f)) {
                Text(quiz.title, style = MaterialTheme.typography.titleMedium)
                Text("${quiz.questionCount} soal, 15 detik per soal", style = MaterialTheme.typography.bodySmall)
            }
            Text(
                if (quiz.inProgress) "Lanjutkan" else "Main",
                Modifier.clip(MaterialTheme.shapes.small).background(Brand.Ink).padding(horizontal = 16.dp, vertical = 10.dp),
                color = Brand.Lime, style = MaterialTheme.typography.labelLarge,
            )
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
    val homeColor = crestColor(match.homeTeam)
    // Dua tim dengan warna perisai yang sama sulit dibedakan; geser salah satunya.
    val awayColor = crestColor(match.awayTeam).let { if (it == homeColor) (it + 1).mod(8) else it }

    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(match.leagueName, style = MaterialTheme.typography.labelMedium)
                    Text(
                        match.kickoffTime.toLocalText(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusChip(match, now)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Team(match.homeTeam, match.homeLogoUrl, homeColor, Modifier.weight(1f))
                ScoreColumn(match.homeTeam, if (open) home else match.homeScore, open) { home = it }
                Text(":", Modifier.padding(horizontal = 6.dp), style = ScoreStyle.copy(fontSize = 28.sp))
                ScoreColumn(match.awayTeam, if (open) away else match.awayScore, open) { away = it }
                Team(match.awayTeam, match.awayLogoUrl, awayColor, Modifier.weight(1f))
            }
            if (open) {
                PredictionActions(match, home, away, busyMatchId, onSave, onDouble)
            } else {
                PredictionOutcome(match.status, saved)
            }
        }
    }
}

@Composable
private fun PredictionActions(
    match: Match,
    home: Int,
    away: Int,
    busyMatchId: String?,
    onSave: (Int, Int) -> Unit,
    onDouble: () -> Unit,
) {
    val saved = match.prediction
    val changed = saved == null || saved.home != home || saved.away != away
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            onClick = { onSave(home, away) },
            enabled = changed && busyMatchId == null,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.buttonColors(
                disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
                disabledContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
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
        when {
            saved?.isDoublePoints == true -> DoubleBadge()
            saved != null && match.doubleAvailable -> OutlinedButton(
                onClick = onDouble,
                enabled = busyMatchId == null,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, Modifier.size(18.dp))
                Text("Tonton iklan untuk 2x poin", Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun DoubleBadge() {
    Row(
        Modifier.clip(MaterialTheme.shapes.small).background(Brand.Gold).padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_bolt), contentDescription = null, Modifier.size(16.dp), tint = Brand.Ink)
        Text("2x poin aktif", color = Brand.Ink, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun PredictionOutcome(status: MatchStatus, prediction: Prediction?) {
    if (prediction == null || status == MatchStatus.CANCELLED) {
        Text(
            if (prediction == null) "Kamu tidak menebak pertandingan ini."
            else "Pertandingan ditunda atau batal, jadi tidak ada poin.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Tebakanmu ${prediction.home}-${prediction.away}" +
                    if (prediction.isCalculated) "" else ". Menunggu hasil akhir.",
                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
            )
            if (prediction.isCalculated) {
                val won = prediction.pointsEarned > 0
                Text(
                    "+${prediction.pointsEarned} poin",
                    Modifier.clip(MaterialTheme.shapes.small)
                        .background(if (won) Brand.Lime else MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    color = if (won) Brand.Ink else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        if (prediction.isDoublePoints) DoubleBadge()
    }
}

@Composable
private fun StatusChip(match: Match, now: Instant) {
    val left = match.kickoffTime - now
    val colors = MaterialTheme.colorScheme
    val (text, container, content) = when {
        match.status == MatchStatus.FINISHED -> Triple("Selesai", colors.surfaceVariant, colors.onSurfaceVariant)
        match.status == MatchStatus.CANCELLED -> Triple("Ditunda/batal", colors.surfaceVariant, colors.onSurfaceVariant)
        match.isOpen(now) && left < 1.hours -> Triple("Tutup ${left.toCountdown()}", Brand.Gold, Brand.Ink)
        match.isOpen(now) ->
            Triple("Tutup ${left.toCountdown()}", colors.primaryContainer, colors.onPrimaryContainer)
        match.status == MatchStatus.LIVE -> Triple("Berlangsung", Color(0xFFC62828), Color.White)
        else -> Triple("Terkunci", colors.surfaceVariant, colors.onSurfaceVariant)
    }
    Text(
        text,
        Modifier.clip(MaterialTheme.shapes.small).background(container).padding(horizontal = 8.dp, vertical = 4.dp),
        color = content, style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
private fun Team(name: String, logoUrl: String?, color: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Crest(name, logoUrl, color = color)
        Text(
            name, Modifier.padding(horizontal = 6.dp),
            style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center,
            minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ScoreColumn(team: String, score: Int?, editable: Boolean, onChange: (Int) -> Unit) {
    val value = score ?: 0
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (editable) StepButton("+", "Tambah skor $team", value < 20) { onChange(value + 1) }
        AnimatedContent(
            score,
            Modifier.clip(MaterialTheme.shapes.small).background(Brand.Tile),
            transitionSpec = {
                val direction = if ((targetState ?: 0) > (initialState ?: 0)) 1 else -1
                slideInVertically { it * direction } togetherWith slideOutVertically { -it * direction }
            },
            label = "skor",
        ) { shown ->
            Box(Modifier.size(width = 48.dp, height = 56.dp), contentAlignment = Alignment.Center) {
                Text(shown?.toString() ?: "–", color = Brand.OnPitch, style = ScoreStyle)
            }
        }
        if (editable) StepButton("−", "Kurangi skor $team", value > 0) { onChange(value - 1) }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick, Modifier.semantics { contentDescription = description }, enabled,
        shape = MaterialTheme.shapes.small,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) { Text(symbol, style = MaterialTheme.typography.titleLarge) }
}
