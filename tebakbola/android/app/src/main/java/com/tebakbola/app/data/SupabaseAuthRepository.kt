package com.tebakbola.app.data

import com.tebakbola.app.domain.AuthRepository
import com.tebakbola.app.domain.AuthState
import com.tebakbola.app.domain.GameException
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class SupabaseAuthRepository(private val client: SupabaseClient) : AuthRepository {

    override val state: Flow<AuthState> = client.auth.sessionStatus.map { status ->
        when (status) {
            is SessionStatus.Initializing -> AuthState.Loading
            is SessionStatus.Authenticated -> status.session.user?.let { AuthState.SignedIn(it.id) } ?: AuthState.SignedOut
            is SessionStatus.NotAuthenticated -> AuthState.SignedOut
            // Token gagal disegarkan (biasanya offline): tetap masuk, permintaan berikutnya menampilkan error jaringan.
            is SessionStatus.RefreshFailure ->
                client.auth.currentUserOrNull()?.let { AuthState.SignedIn(it.id) } ?: AuthState.Loading
        }
    }.distinctUntilChanged()

    override suspend fun signInWithGoogle(idToken: String, rawNonce: String) = guarded {
        client.auth.signInWith(IDToken) {
            this.idToken = idToken
            provider = Google
            nonce = rawNonce
        }
    }

    /** Selalu keluar dari perangkat ini, walau offline atau akunnya baru saja dihapus. */
    override suspend fun signOut() {
        try {
            guarded { client.auth.signOut() }
        } catch (_: GameException) {
            client.auth.clearSession()
        }
    }
}
