package com.tebakbola.app.ui.quiz

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tebakbola.app.domain.AdGate
import com.tebakbola.app.domain.Quiz
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.ShowMessages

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
    LoadContent(quizzes, viewModel::refresh) { list ->
        QuizListContent(list, busy, { onPlay(it.id) }, { viewModel.replay(it, ads) { onPlay(it.id) } })
    }
}

@Composable
fun QuizListContent(quizzes: List<Quiz>, busy: Boolean, onPlay: (Quiz) -> Unit, onReplay: (Quiz) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Kuis bola", style = MaterialTheme.typography.titleLarge)
            Text("15 detik per soal. Jawab di bawah 5 detik untuk bonus poin.")
        }
        if (quizzes.isEmpty()) item { Text("Belum ada kuis aktif.") }
        items(quizzes, key = { it.id }) { quiz ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(quiz.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(quiz.category, "${quiz.questionCount} soal", statusText(quiz)).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (quiz.needsAdToPlay) {
                        OutlinedButton({ onReplay(quiz) }, Modifier.fillMaxWidth(), enabled = !busy) {
                            Text("Ulangi kuis (tonton iklan)")
                        }
                    } else {
                        Button({ onPlay(quiz) }, Modifier.fillMaxWidth(), enabled = !busy) {
                            Text(if (quiz.inProgress) "Lanjutkan" else "Main")
                        }
                    }
                }
            }
        }
    }
}

private fun statusText(quiz: Quiz) = when {
    quiz.inProgress -> "Sedang dikerjakan"
    quiz.bestScore != null -> "Selesai - Skor ${quiz.bestScore}"
    else -> "Belum dikerjakan"
}
