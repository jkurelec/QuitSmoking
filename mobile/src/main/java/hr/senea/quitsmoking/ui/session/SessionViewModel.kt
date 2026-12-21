package hr.senea.quitsmoking.ui.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.senea.quitsmoking.data.auth.AuthRepository
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class SessionState {
    data object Loading : SessionState()
    data object LoggedIn : SessionState()
    data object LoggedOut : SessionState()
}

@HiltViewModel
class SessionViewModel @Inject constructor(
    private val repository: AuthRepository
) : ViewModel() {

    var sessionState: SessionState by mutableStateOf(SessionState.Loading)
        private set

    init {
        viewModelScope.launch {
            sessionState = if (repository.hasActiveSession()) {
                SessionState.LoggedIn
            } else {
                SessionState.LoggedOut
            }
        }
    }

    fun onLoginSuccess() {
        sessionState = SessionState.LoggedIn
    }
}
