package hr.senea.quitsmoking.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import hr.senea.quitsmoking.data.auth.AuthRepository
import hr.senea.quitsmoking.data.local.TokenDataStore
import hr.senea.quitsmoking.data.log.SmokeLog
import hr.senea.quitsmoking.data.log.SmokeLogStore
import hr.senea.quitsmoking.data.plan.PlanStats
import hr.senea.quitsmoking.data.plan.PricePoint
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.data.plan.QuitPlanStore
import hr.senea.quitsmoking.util.JwtUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

private const val TICK_MILLIS = 30_000L

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val logStore: SmokeLogStore,
    planStore: QuitPlanStore,
    private val authRepository: AuthRepository,
    tokenDataStore: TokenDataStore
) : ViewModel() {

    // The current time, refreshed twice a minute so the smoke-free clock and "today" keep moving.
    val now: StateFlow<Long> = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(TICK_MILLIS)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), System.currentTimeMillis())

    val log: StateFlow<SmokeLog> =
        logStore.log.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmokeLog())

    val prices: StateFlow<List<PricePoint>> =
        planStore.prices.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Signed-in user's name, or null when using the app without an account.
    val accountName: StateFlow<String?> = tokenDataStore.accessToken
        .map { token -> token?.let { JwtUtils.getUsername(it) ?: "" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // Records the cigarette with its time and its cost at the plan's current price.
    fun smokeOne(plan: QuitPlan, day: LocalDate) {
        viewModelScope.launch { logStore.add(day, PlanStats.newEntry(plan, System.currentTimeMillis())) }
    }

    fun signOut() {
        viewModelScope.launch { authRepository.logout() }
    }
}
