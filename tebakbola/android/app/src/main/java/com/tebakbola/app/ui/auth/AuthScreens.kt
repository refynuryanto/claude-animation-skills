package com.tebakbola.app.ui.auth

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tebakbola.app.domain.suggestUsername
import com.tebakbola.app.ui.OnPitch
import com.tebakbola.app.ui.components.LimeButton
import com.tebakbola.app.ui.components.PRIVACY_URL
import com.tebakbola.app.ui.components.openLink
import com.tebakbola.app.ui.theme.Brand

@Composable
private fun AuthLayout(content: @Composable ColumnScope.() -> Unit) = OnPitch {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        content = content,
    )
}

@Composable
private fun ErrorText(error: String?) {
    if (error != null) Text(error, color = Brand.Red)
}

@Composable
fun SignInScreen(viewModel: AuthViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val context = LocalContext.current
    AuthLayout {
        Text(
            "SLW\nSkor", color = Brand.Lime,
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 96.sp, lineHeight = 82.sp),
        )
        Text(
            "Tebak skor, main kuis bola, dan naik klasemen. Gratis, tanpa taruhan uang.",
            Modifier.padding(bottom = 24.dp), style = MaterialTheme.typography.bodyLarge,
        )
        LimeButton(
            onClick = { if (activity != null) viewModel.signIn { requestGoogleToken(activity) } },
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (state.busy) "Memproses..." else "Masuk dengan Google") }
        ErrorText(state.error)
        TextButton(
            onClick = { openLink(context, PRIVACY_URL) }, Modifier.align(Alignment.CenterHorizontally),
            colors = ButtonDefaults.textButtonColors(contentColor = Brand.OnPitch),
        ) { Text("Kebijakan privasi") }
    }
}

@Composable
fun ProfileSetupScreen(viewModel: AuthViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var username by rememberSaveable { mutableStateOf(suggestUsername()) }
    var team by rememberSaveable { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Brand.OnPitch, unfocusedTextColor = Brand.OnPitch,
        focusedBorderColor = Brand.Lime, unfocusedBorderColor = Brand.OnPitchMuted,
        focusedLabelColor = Brand.Lime, unfocusedLabelColor = Brand.OnPitchMuted,
        focusedSupportingTextColor = Brand.OnPitchMuted, unfocusedSupportingTextColor = Brand.OnPitchMuted,
        cursorColor = Brand.Lime,
    )
    AuthLayout {
        Text("Siap main!", style = MaterialTheme.typography.displaySmall)
        Text("Ini username-mu. Langsung pakai, atau ganti sesukamu.", style = MaterialTheme.typography.bodyLarge)
        OutlinedTextField(
            username, { username = it.take(20) },
            label = { Text("Username") },
            supportingText = { Text("3-20 karakter: huruf, angka, garis bawah. Tampil di klasemen.") },
            trailingIcon = {
                IconButton(onClick = { username = suggestUsername() }) {
                    Icon(Icons.Rounded.Refresh, "Acak username", tint = Brand.Lime)
                }
            },
            singleLine = true, colors = fieldColors, shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            team, { team = it.take(50) },
            label = { Text("Klub favorit (opsional)") },
            singleLine = true, colors = fieldColors, shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        )
        LimeButton(
            onClick = { viewModel.createProfile(username, team, onDone) },
            enabled = !state.busy && username.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Mulai main") }
        ErrorText(state.error)
        TextButton(
            onClick = viewModel::signOut, Modifier.align(Alignment.CenterHorizontally),
            colors = ButtonDefaults.textButtonColors(contentColor = Brand.OnPitch),
        ) { Text("Pakai akun lain") }
    }
}
