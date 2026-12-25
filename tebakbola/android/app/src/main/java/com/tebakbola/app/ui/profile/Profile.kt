package com.tebakbola.app.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tebakbola.app.core.Load
import com.tebakbola.app.core.attempt
import com.tebakbola.app.core.reload
import com.tebakbola.app.domain.AuthRepository
import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.GameException
import com.tebakbola.app.domain.GameRepository
import com.tebakbola.app.domain.HistoryItem
import com.tebakbola.app.domain.Profile
import com.tebakbola.app.ui.components.Avatar
import com.tebakbola.app.ui.components.LoadContent
import com.tebakbola.app.ui.components.PRIVACY_URL
import com.tebakbola.app.ui.components.PitchHeader
import com.tebakbola.app.ui.components.ShowMessages
import com.tebakbola.app.ui.components.openLink
import com.tebakbola.app.ui.components.toLocalText
import com.tebakbola.app.ui.theme.ScoreStyle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

data class ProfileData(val profile: Profile, val history: List<HistoryItem>)

class ProfileViewModel(private val auth: AuthRepository, private val game: GameRepository) : ViewModel() {
    private val _data = MutableStateFlow<Load<ProfileData>>(Load.Loading)
    val data: StateFlow<Load<ProfileData>> = _data.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    init {
        refresh()
    }

    fun refresh() {
        _data.value = Load.Loading
        viewModelScope.launch {
            _data.value = reload(_data.value) {
                val profile = game.profile() ?: throw GameException(GameError.PROFILE_REQUIRED)
                ProfileData(profile, game.history())
            }
        }
    }

    fun signOut() = act {
        attempt({}) { game.setFcmToken(null) }  // berhenti menerima notifikasi akun lama
        auth.signOut()
    }

    fun deleteAccount() = act {
        game.deleteAccount()
        auth.signOut()
    }

    private fun act(block: suspend () -> Unit) {
        viewModelScope.launch { attempt({ _messages.send(it.message) }, block) }
    }
}

@Composable
fun ProfileScreen(viewModel: ProfileViewModel, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val data by viewModel.data.collectAsStateWithLifecycle()
    ShowMessages(viewModel.messages, snackbar)
    Column(Modifier.fillMaxSize()) {
        PitchHeader {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onBack, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
                Text("Profil", style = MaterialTheme.typography.headlineMedium)
            }
        }
        LoadContent(data, viewModel::refresh) { ProfileContent(it, viewModel::signOut, viewModel::deleteAccount) }
    }
}

@Composable
fun ProfileContent(data: ProfileData, onSignOut: () -> Unit, onDelete: () -> Unit) {
    val profile = data.profile
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Avatar(profile.username, 72.dp)
                Column {
                    Text(profile.username, style = MaterialTheme.typography.headlineSmall)
                    profile.favoriteTeam?.let {
                        Text("Klub favorit: $it", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row {
                        Stat("Poin bulan ini", "${profile.monthlyPoints}", Modifier.weight(1f))
                        Stat("Peringkat bulan ini", profile.rank?.let { "#$it" } ?: "–", Modifier.weight(1f))
                    }
                    Row {
                        Stat("Total poin", "${profile.totalPoints}", Modifier.weight(1f))
                        Stat("Akurasi tebakan", profile.accuracyPercent?.let { "$it%" } ?: "–", Modifier.weight(1f))
                    }
                }
            }
        }
        item { Text("Riwayat", style = MaterialTheme.typography.titleLarge) }
        if (data.history.isEmpty()) item { Text("Belum ada riwayat.") }
        items(data.history) { item ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${item.detail}\n${item.at.toLocalText()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("+${item.points}", style = ScoreStyle.copy(fontSize = 28.sp, lineHeight = 32.sp))
            }
        }
        item {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            OutlinedButton(onSignOut, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) { Text("Keluar") }
            TextButton({ openLink(context, PRIVACY_URL) }, Modifier.fillMaxWidth()) { Text("Kebijakan privasi") }
            TextButton({ confirmDelete = true }, Modifier.fillMaxWidth()) {
                Text("Hapus akun", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus akun?") },
            text = { Text("Profil, poin, dan riwayatmu dihapus permanen dan tidak bisa dikembalikan.") },
            confirmButton = {
                TextButton({
                    confirmDelete = false
                    onDelete()
                }) { Text("Hapus permanen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton({ confirmDelete = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = ScoreStyle)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
