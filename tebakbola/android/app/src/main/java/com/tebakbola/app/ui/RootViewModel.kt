package com.tebakbola.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tebakbola.app.core.attempt
import com.tebakbola.app.domain.AuthRepository
import com.tebakbola.app.domain.AuthState
import com.tebakbola.app.domain.GameError
import com.tebakbola.app.domain.GameRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

sealed interface RootState {
    data object Loading : RootState
    data object SignedOut : RootState
    data object NeedsProfile : RootState
    data class Ready(val userId: String) : RootState
    data class Failed(val error: GameError) : RootState
}

class RootViewModel(auth: AuthRepository, private val game: GameRepository) : ViewModel() {
    private val reload = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<RootState> = combine(auth.state, reload) { state, _ -> state }
        .transformLatest { authState ->
            when (authState) {
                AuthState.Loading -> emit(RootState.Loading)
                AuthState.SignedOut -> emit(RootState.SignedOut)
                is AuthState.SignedIn -> {
                    emit(RootState.Loading)
                    attempt({ emit(RootState.Failed(it)) }) {
                        val hasProfile = game.profile() != null
                        emit(if (hasProfile) RootState.Ready(authState.userId) else RootState.NeedsProfile)
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, RootState.Loading)

    fun refresh() {
        reload.value++
    }
}
