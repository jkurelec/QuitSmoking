package hr.senea.quitsmoking.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.senea.quitsmoking.data.local.OnboardingStore
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AppState {
    data object Loading : AppState
    data object Welcome : AppState
    data object NeedsSetup : AppState
    data class Ready(val plan: QuitPlan) : AppState
}

// Decides the first screen: on first entry the welcome (sign in, register, or skip), then setup
// until a plan is saved, then Home. An account is optional and only backs data up online.
@HiltViewModel
class AppViewModel @Inject constructor(
    private val planStore: QuitPlanStore,
    private val onboardingStore: OnboardingStore
) : ViewModel() {

    val state: StateFlow<AppState> = combine(planStore.plan, onboardingStore.welcomeDone) { plan, welcomeDone ->
        // Having a plan means the user is past the welcome, even if it was never shown (a plan
        // saved before the welcome existed). Recording that keeps "Change plan", which clears the
        // plan, going straight back to setup instead of the sign-in welcome.
        if (plan != null && !welcomeDone) onboardingStore.markWelcomeDone()
        when {
            plan != null -> AppState.Ready(plan)
            !welcomeDone -> AppState.Welcome
            else -> AppState.NeedsSetup
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppState.Loading)

    // Bumped on every "Change plan", so setup gets a fresh SetupViewModel (back on page 1) rather
    // than the activity-scoped one left over from the previous run.
    var setupSession by mutableIntStateOf(0)
        private set

    // "Change plan" in progress: setup is shown over an existing plan, which stays saved (and
    // in use) until the edited one replaces it — so the user can back out and keep it.
    var editingPlan by mutableStateOf(false)
        private set

    // Signed in, registered, or chose to continue without an account: either way, on to setup.
    fun finishWelcome() {
        viewModelScope.launch { onboardingStore.markWelcomeDone() }
    }

    fun startEditingPlan() {
        setupSession++
        editingPlan = true
    }

    // Called when the edited plan has been saved, or when the user keeps the current one.
    fun stopEditingPlan() {
        editingPlan = false
    }
}
