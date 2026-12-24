package com.tebakbola.app.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tebakbola.app.core.attempt
import com.tebakbola.app.domain.AuthRepository
import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.GameException
import com.tebakbola.app.domain.GameRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuthUiState(val busy: Boolean = false, val error: String? = null)

class AuthViewModel(private val auth: AuthRepository, private val game: GameRepository) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    /** [requestToken] membuka pemilih akun Google; null berarti pengguna membatalkan. */
    fun signIn(requestToken: suspend () -> GoogleToken?) = launch {
        val token = try {
            requestToken()
        } catch (e: GoogleSignInException) {
            _state.value = AuthUiState(error = e.message)
            return@launch
        }
        if (token != null) auth.signInWithGoogle(token.idToken, token.rawNonce)
    }

    fun createProfile(username: String, favoriteTeam: String, onDone: () -> Unit) = launch {
        try {
            game.createProfile(username.trim(), favoriteTeam.trim().ifEmpty { null })
        } catch (e: GameException) {
            // Permintaan sebelumnya ternyata berhasil walau jawabannya tidak sampai.
            if (e.error != GameError.PROFILE_EXISTS) throw e
        }
        onDone()
    }

    fun signOut() = launch { auth.signOut() }

    private fun launch(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.value = AuthUiState(busy = true)
        viewModelScope.launch {
            attempt({ _state.value = AuthUiState(error = it.message) }, block)
            _state.value = _state.value.copy(busy = false)
        }
    }
}
