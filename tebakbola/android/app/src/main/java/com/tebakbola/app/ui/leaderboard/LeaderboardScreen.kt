package com.tebakbola.app.ui.leaderboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.tebakbola.app.R
import com.tebakbola.app.ads.BannerAd
import com.tebakbola.app.domain.Campaign
import com.tebakbola.app.domain.Leaderboard
import com.tebakbola.app.domain.LeaderboardEntry
import com.tebakbola.app.domain.LeaderboardPeriod
import com.tebakbola.app.ui.components.Avatar
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.PitchHeader
import com.tebakbola.app.ui.components.pitch
import com.tebakbola.app.ui.components.toCountdown
import com.tebakbola.app.ui.theme.Brand
import com.tebakbola.app.ui.theme.ScoreStyle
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
        PitchHeader(markings = false) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Klasemen", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                PeriodSwitch(state.period, viewModel::select)
            }
        }
        LoadContent(state.board, viewModel::refresh, Modifier.weight(1f)) { board ->
            // Hadiah berlaku per bulan, jadi tidak ditampilkan di klasemen mingguan.
            val campaign = state.campaign.takeIf { state.period == LeaderboardPeriod.MONTH }
            LeaderboardContent(board, campaign, now, Modifier.weight(1f))
        }
        BannerAd()
    }
}

@Composable
private fun PeriodSwitch(selected: LeaderboardPeriod, onSelect: (LeaderboardPeriod) -> Unit) {
    Row(Modifier.clip(MaterialTheme.shapes.medium).background(Brand.Tile).selectableGroup()) {
        LeaderboardPeriod.entries.forEach { period ->
            val active = period == selected
            Text(
                if (period == LeaderboardPeriod.MONTH) "Bulan" else "Minggu",
                Modifier.clip(MaterialTheme.shapes.medium)
                    .background(if (active) Brand.Lime else Color.Transparent)
                    .selectable(active, role = Role.Tab) { onSelect(period) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                color = if (active) Brand.Ink else Brand.OnPitch,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
fun LeaderboardContent(board: Leaderboard, campaign: Campaign?, now: Instant, modifier: Modifier = Modifier) {
    Column(modifier) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item { PodiumStage(board, now) }
            if (campaign != null) item { CampaignCard(campaign) }
            items(board.entries.drop(3), key = { it.rank }) { entry ->
                EntryRow(entry, Modifier.padding(horizontal = 16.dp))
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        val me = board.me
        Surface(color = Brand.Lime, contentColor = Brand.Ink, modifier = Modifier.fillMaxWidth()) {
            if (me != null) {
                EntryRow(me, Modifier.padding(horizontal = 16.dp), pinned = true)
            } else {
                Text("Kamu belum punya poin di periode ini.", Modifier.padding(16.dp), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun PodiumStage(board: Leaderboard, now: Instant) {
    CompositionLocalProvider(LocalContentColor provides Brand.OnPitch) {
        Column(Modifier.fillMaxWidth().pitch(markings = false).padding(horizontal = 16.dp)) {
            Text(
                "Reset dalam ${(board.periodEnd - now).toCountdown()}",
                color = Brand.OnPitchMuted, style = MaterialTheme.typography.bodyMedium,
            )
            if (board.entries.isEmpty()) {
                Text(
                    "Belum ada poin di periode ini. Jadilah yang pertama!",
                    Modifier.padding(vertical = 24.dp), style = MaterialTheme.typography.titleMedium,
                )
            } else {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    PodiumStep(board.entries.getOrNull(1), 72.dp, Brand.Silver, Modifier.weight(1f))
                    PodiumStep(board.entries.getOrNull(0), 104.dp, Brand.Gold, Modifier.weight(1f))
                    PodiumStep(board.entries.getOrNull(2), 52.dp, Brand.Bronze, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PodiumStep(entry: LeaderboardEntry?, height: Dp, color: Color, modifier: Modifier) {
    if (entry == null) {
        Spacer(modifier)
        return
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.border(3.dp, color, CircleShape).padding(5.dp)) {
            Avatar(entry.username, if (entry.rank == 1) 64.dp else 48.dp)
        }
        Text(
            entry.username, Modifier.padding(top = 8.dp),
            color = if (entry.isMe) Brand.Lime else Color.Unspecified,
            style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text("${entry.points} poin", color = Brand.OnPitchMuted, style = MaterialTheme.typography.bodySmall)
        Box(
            Modifier.padding(top = 8.dp).fillMaxWidth().height(height)
                .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)).background(color),
            contentAlignment = Alignment.Center,
        ) { Text("${entry.rank}", color = Brand.Ink, style = ScoreStyle) }
    }
}

@Composable
private fun CampaignCard(campaign: Campaign) {
    var showTerms by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(16.dp), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(Brand.Gold),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_trophy), contentDescription = null, tint = Brand.Ink)
                    if (campaign.prizeImageUrl != null) {
                        AsyncImage(campaign.prizeImageUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(campaign.prizeTitle, style = MaterialTheme.typography.titleMedium)
                    Text("Untuk ${campaign.winnerCount} pemenang bulan ini", style = MaterialTheme.typography.bodyMedium)
                }
                Text(
                    if (campaign.unlocked) "Terbuka" else "Terkunci",
                    Modifier.clip(MaterialTheme.shapes.small).background(if (campaign.unlocked) Brand.Lime else Brand.Gold)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    color = Brand.Ink, style = MaterialTheme.typography.labelMedium,
                )
            }
            val fraction = if (campaign.unlocked) 1f else (campaign.progress.toFloat() / campaign.target).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).height(8.dp),
                trackColor = MaterialTheme.colorScheme.outlineVariant,
            )
            Text(
                if (campaign.unlocked) "Target bersama tercapai. Hadiah utama terbuka!"
                else "${campaign.progress} dari ${campaign.target} tebakan dan kuis semua pemain. Main terus untuk membuka hadiahnya!",
                Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium,
            )
            if (!campaign.unlocked && campaign.consolationTitle != null) {
                Text("Bila tidak tercapai: ${campaign.consolationTitle}", style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider(Modifier.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                if (campaign.qualified) "Kamu memenuhi syarat hadiah" else "Syarat kamu",
                style = MaterialTheme.typography.titleSmall,
            )
            RequirementRow("Hari aktif", "${campaign.myActiveDays} / ${campaign.minActiveDays}", campaign.myActiveDays >= campaign.minActiveDays)
            RequirementRow("Tebakan dan kuis", "${campaign.myActivity} / ${campaign.minActivity}", campaign.myActivity >= campaign.minActivity)
            RequirementRow("Poin hadiah", campaign.myRank?.let { "${campaign.myPoints} (peringkat $it)" } ?: "${campaign.myPoints}", null)
            Text(
                "Poin hadiah tidak menghitung bonus dari iklan.",
                Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
            )
            TextButton({ showTerms = true }, contentPadding = PaddingValues(0.dp)) { Text("Syarat & ketentuan") }
        }
    }
    if (showTerms) {
        AlertDialog(
            onDismissRequest = { showTerms = false },
            confirmButton = { TextButton({ showTerms = false }) { Text("Tutup") } },
            title = { Text("Syarat & ketentuan") },
            text = { Text(campaign.terms, Modifier.verticalScroll(rememberScrollState())) },
        )
    }
}

/** [met] null = hanya informasi, bukan syarat. */
@Composable
private fun RequirementRow(label: String, value: String, met: Boolean?) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            when (met) { true -> "$value, terpenuhi"; false -> "$value, belum"; null -> value },
            style = MaterialTheme.typography.titleSmall,
            color = if (met == true) MaterialTheme.colorScheme.primary else Color.Unspecified,
        )
    }
}

@Composable
private fun EntryRow(entry: LeaderboardEntry, modifier: Modifier = Modifier, pinned: Boolean = false) {
    Row(
        modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("${entry.rank}", Modifier.width(32.dp), style = ScoreStyle.copy(fontSize = 24.sp, lineHeight = 28.sp))
        Avatar(entry.username, 36.dp)
        Text(
            if (entry.isMe) "${entry.username} (kamu)" else entry.username,
            Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (entry.isMe && !pinned) MaterialTheme.colorScheme.primary else Color.Unspecified,
            style = MaterialTheme.typography.titleSmall,
        )
        Text("${entry.points}", style = ScoreStyle.copy(fontSize = 24.sp, lineHeight = 28.sp))
    }
}
