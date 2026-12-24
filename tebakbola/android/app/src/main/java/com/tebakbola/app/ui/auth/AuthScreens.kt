package com.tebakbola.app.ui.auth

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
private fun AuthLayout(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
private fun ErrorText(error: String?) {
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
}

@Composable
fun SignInScreen(viewModel: AuthViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    AuthLayout {
        Text("TebakBola", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
        Text(
            "Tebak skor, main kuis bola, dan naik klasemen. Gratis, tanpa taruhan uang.",
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = { if (activity != null) viewModel.signIn { requestGoogleToken(activity) } },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.busy) "Memproses..." else "Masuk dengan Google") }
        ErrorText(state.error)
    }
}

@Composable
fun ProfileSetupScreen(viewModel: AuthViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var username by rememberSaveable { mutableStateOf("") }
    var team by rememberSaveable { mutableStateOf("") }
    AuthLayout {
        Text("Buat profil", style = MaterialTheme.typography.headlineMedium)
        OutlinedTextField(
            username, { username = it.take(20) },
            label = { Text("Username") },
            supportingText = { Text("3-20 karakter: huruf, angka, garis bawah. Tampil di klasemen.") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            team, { team = it.take(50) },
            label = { Text("Klub favorit (opsional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { viewModel.createProfile(username, team, onDone) },
            enabled = !state.busy && username.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Mulai main") }
        ErrorText(state.error)
        TextButton(onClick = viewModel::signOut) { Text("Pakai akun lain") }
    }
}
