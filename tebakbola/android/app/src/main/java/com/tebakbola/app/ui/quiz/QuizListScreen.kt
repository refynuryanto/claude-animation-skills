package com.tebakbola.app.ui.quiz

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tebakbola.app.R
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.PitchTitle
import com.tebakbola.app.ui.components.ShowMessages
import com.tebakbola.app.ui.theme.Brand
import com.tebakbola.app.ui.theme.ScoreStyle

@Composable
fun QuizListScreen(
    viewModel: QuizListViewModel,
    ads: AdGate,
    snackbar: SnackbarHostState,
    onPlay: (String) -> Unit,
) {
    val quizzes by viewModel.quizzes.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    ShowMessages(viewModel.messages, snackbar)
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    Column(Modifier.fillMaxSize()) {
        PitchTitle("Kuis bola", "15 detik per soal. Jawab di bawah 5 detik untuk bonus poin.")
        LoadContent(quizzes, viewModel::refresh) { list ->
            QuizListContent(list, busy, { onPlay(it.id) }, { viewModel.replay(it, ads) { onPlay(it.id) } })
        }
    }
}

@Composable
fun QuizListContent(quizzes: List<Quiz>, busy: Boolean, onPlay: (Quiz) -> Unit, onReplay: (Quiz) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (quizzes.isEmpty()) item { Text("Belum ada kuis aktif.") }
        items(quizzes, key = { it.id }) { quiz -> QuizCard(quiz, busy, { onPlay(quiz) }, { onReplay(quiz) }) }
    }
}

@Composable
private fun QuizCard(quiz: Quiz, busy: Boolean, onPlay: () -> Unit, onReplay: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ScoreBox(quiz)
                Column(Modifier.weight(1f)) {
                    Text(quiz.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(quiz.category, "${quiz.questionCount} soal").joinToString(", "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(statusText(quiz), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (quiz.needsAdToPlay) {
                OutlinedButton(onReplay, Modifier.fillMaxWidth(), enabled = !busy, shape = MaterialTheme.shapes.medium) {
                    Text("Ulangi kuis (tonton iklan)")
                }
            } else {
                Button(onPlay, Modifier.fillMaxWidth(), enabled = !busy, shape = MaterialTheme.shapes.medium) {
                    Text(if (quiz.inProgress) "Lanjutkan" else "Main")
                }
            }
        }
    }
}

/** Skor terbaik, atau ikon kuis bila belum pernah selesai. */
@Composable
private fun ScoreBox(quiz: Quiz) {
    Box(
        Modifier.size(64.dp).clip(MaterialTheme.shapes.medium).background(Brand.Pitch),
        contentAlignment = Alignment.Center,
    ) {
        if (quiz.bestScore != null) {
            Text("${quiz.bestScore}", color = Brand.Lime, style = ScoreStyle.copy(fontSize = 32.sp))
        } else {
            Icon(painterResource(R.drawable.ic_quiz), contentDescription = null, Modifier.size(32.dp), tint = Brand.Lime)
        }
    }
}

private fun statusText(quiz: Quiz) = when {
    quiz.inProgress -> "Sedang dikerjakan"
    quiz.bestScore != null -> "Selesai - Skor ${quiz.bestScore}"
    else -> "Belum dikerjakan"
}
