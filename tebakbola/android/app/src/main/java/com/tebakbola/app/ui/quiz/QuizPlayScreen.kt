package com.tebakbola.app.ui.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.AnswerOutcome
import com.tebakbola.app.domain.QuizResult
import com.tebakbola.app.ui.components.CenteredLoading
import com.tebakbola.app.ui.components.CenteredMessage
import com.tebakbola.app.ui.components.ShowMessages

@Composable
fun QuizPlayScreen(viewModel: QuizPlayViewModel, ads: AdGate, snackbar: SnackbarHostState, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    ShowMessages(viewModel.messages, snackbar)
    when (val current = state) {
        QuizPlayState.Loading -> CenteredLoading()
        is QuizPlayState.Failed -> CenteredMessage(current.error.message, onRetry = viewModel::load)
        is QuizPlayState.Playing -> QuestionContent(current, viewModel::answer) { viewModel.useLifeline(ads) }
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

@Composable
fun QuestionContent(state: QuizPlayState.Playing, onAnswer: (String) -> Unit, onLifeline: () -> Unit) {
    val session = state.session
    val question = session.question ?: return
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text("Soal ${session.index + 1} dari ${session.total}", style = MaterialTheme.typography.labelLarge)
            Text("Skor ${session.score}", style = MaterialTheme.typography.labelLarge)
        }
        LinearProgressIndicator({ (session.index + 1f) / session.total }, Modifier.fillMaxWidth())

        val seconds = ((state.remainingMs + 999) / 1000).toInt()
        val timerColor =
            if (seconds <= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LinearProgressIndicator(
                { state.remainingMs.toFloat() / QUESTION_MS }, Modifier.weight(1f), color = timerColor,
            )
            Text("$seconds dtk", color = timerColor, style = MaterialTheme.typography.titleMedium)
        }

        Text(question.text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.headlineSmall)
        question.options.toSortedMap().forEach { (key, text) ->
            OptionButton(
                label = "$key. $text",
                enabled = !state.locked && key !in question.eliminated,
                selected = state.selected == key,
                outcome = state.outcome,
            ) { onAnswer(key) }
        }
        Text(
            state.outcome?.let(::outcomeText).orEmpty(),
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
        )
        if (question.lifelineAvailable) {
            TextButton(onLifeline, Modifier.fillMaxWidth(), enabled = !state.locked) {
                Text("Bantuan 50:50 (tonton iklan)")
            }
        }
    }
}

private fun outcomeText(outcome: AnswerOutcome) = when {
    !outcome.correct -> "Belum tepat"
    outcome.bonus > 0 -> "Benar! +${outcome.points} poin, termasuk bonus cepat"
    else -> "Benar! +${outcome.points} poin"
}

@Composable
private fun OptionButton(
    label: String,
    enabled: Boolean,
    selected: Boolean,
    outcome: AnswerOutcome?,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (container, content) = when {
        !selected -> colors.surface to colors.onSurface.copy(alpha = 0.38f)
        outcome == null -> colors.secondaryContainer to colors.onSecondaryContainer
        outcome.correct -> colors.primaryContainer to colors.onPrimaryContainer
        else -> colors.errorContainer to colors.onErrorContainer
    }
    OutlinedButton(
        onClick,
        Modifier.fillMaxWidth().heightIn(min = 56.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = colors.onSurface,
            disabledContainerColor = container,
            disabledContentColor = content,
        ),
    ) { Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge) }
}

@Composable
fun ResultContent(result: QuizResult, busy: Boolean, onReplay: () -> Unit, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Kuis selesai", style = MaterialTheme.typography.headlineSmall)
        Text(
            "${result.score} poin",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text("${result.correctCount} dari ${result.total} jawaban benar")
        Text(
            if (result.pointsAwarded > 0) {
                "+${result.pointsAwarded} poin masuk klasemen"
            } else {
                "Skor terbaikmu tetap ${result.bestScore}"
            },
        )
        Button(onReplay, Modifier.fillMaxWidth(), enabled = !busy) { Text("Ulangi kuis (tonton iklan)") }
        TextButton(onClose, Modifier.fillMaxWidth(), enabled = !busy) { Text("Kembali") }
    }
}
