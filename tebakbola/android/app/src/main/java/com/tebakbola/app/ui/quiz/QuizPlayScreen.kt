package com.tebakbola.app.ui.quiz

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tebakbola.app.R
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.AnswerOutcome
import com.tebakbola.app.domain.QuizResult
import com.tebakbola.app.ui.OnPitch
import com.tebakbola.app.ui.components.CenteredLoading
import com.tebakbola.app.ui.components.CenteredMessage
import com.tebakbola.app.ui.components.LimeButton
import com.tebakbola.app.ui.components.ShowMessages
import com.tebakbola.app.ui.theme.Brand
import com.tebakbola.app.ui.theme.ScoreStyle

@Composable
fun QuizPlayScreen(viewModel: QuizPlayViewModel, ads: AdGate, snackbar: SnackbarHostState, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ShowMessages(viewModel.messages, snackbar)
    OnPitch {
        when (val current = state) {
            QuizPlayState.Loading -> CenteredLoading()
            is QuizPlayState.Failed -> CenteredMessage(current.error.message, onRetry = viewModel::load)
            is QuizPlayState.Playing ->
                QuestionContent(current, viewModel::answer, { viewModel.useLifeline(ads) }, onClose)
            is QuizPlayState.Finished -> {
                LaunchedEffect(current.revealed) { if (!current.revealed) viewModel.revealResult(ads) }
                if (current.revealed) {
                    ResultContent(current.result, current.busy, { viewModel.replay(ads) }, onClose)
                } else {
                    CenteredLoading()
                }
            }
        }
    }
}

@Composable
fun QuestionContent(
    state: QuizPlayState.Playing,
    onAnswer: (String) -> Unit,
    onLifeline: () -> Unit,
    onClose: () -> Unit,
) {
    val session = state.session
    val question = session.question ?: return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose, Modifier.offset(x = (-12).dp)) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Tutup kuis") }
            Text(
                "Soal ${session.index + 1} dari ${session.total}",
                Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge,
            )
            Text("${session.score} poin", color = Brand.Lime, style = MaterialTheme.typography.labelLarge)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(session.total) { i ->
                Box(
                    Modifier.weight(1f).height(4.dp).clip(CircleShape)
                        .background(if (i <= session.index) Brand.Lime else Color.White.copy(alpha = 0.18f)),
                )
            }
        }
        TimerRing(state.remainingMs, Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally))
        Text(
            question.text, Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp),
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
        )
        question.options.toSortedMap().forEach { (key, text) ->
            OptionButton(
                key, text,
                eliminated = key in question.eliminated,
                locked = state.locked,
                selected = state.selected == key,
                outcome = state.outcome,
            ) { onAnswer(key) }
        }
        Text(
            state.outcome?.let { outcomeText(it, timedOut = state.selected == null) }.orEmpty(),
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            color = if (state.outcome?.correct == true) Brand.Lime else Brand.Red,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
        )
        if (question.lifelineAvailable && state.outcome == null) {
            OutlinedButton(
                onLifeline, Modifier.align(Alignment.CenterHorizontally), enabled = !state.locked,
                border = BorderStroke(1.dp, Brand.OnPitchMuted),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = Brand.OnPitch, disabledContentColor = Brand.OnPitchMuted,
                ),
            ) { Text("Bantuan 50:50 (tonton iklan)") }
        }
    }
}

@Composable
private fun TimerRing(remainingMs: Long, modifier: Modifier) {
    val seconds = ((remainingMs + 999) / 1000).toInt()
    val color by animateColorAsState(if (seconds <= 5) Brand.Red else Brand.Lime, label = "timer")
    Box(modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 8.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(Brand.Tile, 0f, 360f, true, topLeft, arc)
            drawArc(Color.White.copy(alpha = 0.14f), 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            drawArc(
                color, -90f, 360f * remainingMs / QUESTION_MS, false, topLeft, arc,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Text("$seconds", color = color, style = ScoreStyle.copy(fontSize = 52.sp, lineHeight = 56.sp))
    }
}

private fun outcomeText(outcome: AnswerOutcome, timedOut: Boolean) = when {
    timedOut -> "Waktu habis"
    !outcome.correct -> "Belum tepat"
    outcome.bonus > 0 -> "Benar! +${outcome.points} poin, termasuk bonus cepat"
    else -> "Benar! +${outcome.points} poin"
}

@Composable
private fun OptionButton(
    key: String,
    text: String,
    eliminated: Boolean,
    locked: Boolean,
    selected: Boolean,
    outcome: AnswerOutcome?,
    onClick: () -> Unit,
) {
    val container by animateColorAsState(
        when {
            !selected -> Color(0xFF12452D)
            outcome == null -> Color(0xFF2C6B4A)
            outcome.correct -> Brand.Lime
            else -> Brand.Red
        },
        label = "pilihan",
    )
    val content = if (selected && outcome != null) Brand.Ink else Brand.OnPitch
    Surface(
        onClick,
        Modifier.fillMaxWidth().alpha(if (eliminated) 0.3f else if (locked && !selected) 0.6f else 1f),
        enabled = !locked && !eliminated,
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = content,
    ) {
        Row(
            Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(36.dp).clip(CircleShape).background(Brand.Tile), contentAlignment = Alignment.Center) {
                Text(key, color = Brand.Lime, style = ScoreStyle.copy(fontSize = 20.sp, lineHeight = 22.sp))
            }
            Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun ResultContent(result: QuizResult, busy: Boolean, onReplay: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Kuis selesai", style = MaterialTheme.typography.headlineMedium)
        Text("${result.score}", color = Brand.Lime, style = ScoreStyle.copy(fontSize = 144.sp, lineHeight = 136.sp))
        Text("${result.correctCount} dari ${result.total} jawaban benar", style = MaterialTheme.typography.titleLarge)
        Text(
            if (result.pointsAwarded > 0) {
                "+${result.pointsAwarded} poin masuk klasemen"
            } else {
                "Skor terbaikmu tetap ${result.bestScore}"
            },
            Modifier.padding(bottom = 24.dp), color = Brand.OnPitchMuted,
        )
        LimeButton(onReplay, Modifier.fillMaxWidth(), enabled = !busy) { Text("Ulangi kuis (tonton iklan)") }
        TextButton(
            onClose, Modifier.fillMaxWidth(), enabled = !busy,
            colors = ButtonDefaults.textButtonColors(contentColor = Brand.OnPitch),
        ) { Text("Kembali") }
    }
}
