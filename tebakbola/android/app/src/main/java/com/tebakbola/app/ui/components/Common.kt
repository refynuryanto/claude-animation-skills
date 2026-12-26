package com.tebakbola.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tebakbola.app.core.Load
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlinx.coroutines.flow.Flow

@Composable
fun CenteredMessage(text: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        if (onRetry != null) Button(onClick = onRetry) { Text("Coba lagi") }
    }
}

@Composable
fun CenteredLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = LocalContentColor.current) }
}

@Composable
fun <T> LoadContent(
    load: Load<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    when (load) {
        Load.Loading -> CenteredLoading(modifier)
        is Load.Failed -> CenteredMessage(load.error.message, modifier, onRetry)
        is Load.Ready -> content(load.data)
    }
}

/** Baris pilihan yang bisa digeser; null = Semua. */
@Composable
fun FilterChips(options: List<String>, selected: String?, onSelect: (String?) -> Unit) {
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
        items(listOf<String?>(null) + options) { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(option ?: "Semua") },
            )
        }
    }
}

@Composable
fun ShowMessages(messages: Flow<String>, host: SnackbarHostState) {
    LaunchedEffect(messages, host) { messages.collect { host.showSnackbar(it) } }
}

private val dateTime = DateTimeFormatter.ofPattern("EEE, d MMM HH:mm", Locale.forLanguageTag("id-ID"))

private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.forLanguageTag("id-ID"))

fun Instant.toLocalTime(): String = time.format(toJavaInstant().atZone(ZoneId.systemDefault()))

/** Zona waktu perangkat: penonton di WITA/WIT melihat jam setempat. */
fun Instant.toLocalText(): String = dateTime.format(toJavaInstant().atZone(ZoneId.systemDefault()))

fun Duration.toCountdown(): String = coerceAtLeast(Duration.ZERO).toComponents { days, hours, minutes, seconds, _ ->
    when {
        days > 0 -> "$days hari $hours jam"
        hours > 0 -> "$hours jam $minutes mnt"
        minutes > 0 -> "$minutes mnt $seconds dtk"
        else -> "$seconds dtk"
    }
}
