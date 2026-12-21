package hr.senea.quitsmoking.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.ui.auth.AuthScreen
import hr.senea.quitsmoking.ui.auth.AuthViewModel

private enum class HomeTab(val label: Int, val selectedIcon: ImageVector, val icon: ImageVector) {
    TODAY(R.string.nav_today, Icons.Filled.Home, Icons.Outlined.Home),
    PLAN(R.string.nav_plan, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    ACCOUNT(R.string.nav_account, Icons.Filled.AccountCircle, Icons.Outlined.AccountCircle)
}

// The app after setup: Today / Plan / Account, switched with the bottom bar.
@Composable
fun HomeScreen(
    plan: QuitPlan,
    onChangePlan: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.TODAY) }
    // Sign-in / registration opened from the Account tab; covers the whole screen.
    var authRegister by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val authViewModel: AuthViewModel = hiltViewModel()

    val now by viewModel.now.collectAsState()
    val log by viewModel.log.collectAsState()
    val prices by viewModel.prices.collectAsState()
    val accountName by viewModel.accountName.collectAsState()

    // Back on another tab returns to Today, as with other bottom-bar apps; on Today it leaves.
    BackHandler(enabled = tab != HomeTab.TODAY && authRegister == null) { tab = HomeTab.TODAY }

    AnimatedContent(
        targetState = authRegister != null,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "homeAuth"
    ) { showingAuth ->
        if (showingAuth) {
            AuthScreen(
                onLoginSuccess = { authRegister = null },
                onBack = { authRegister = null },
                viewModel = authViewModel
            )
        } else {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        HomeTab.entries.forEach { entry ->
                            val selected = entry == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { tab = entry },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) entry.selectedIcon else entry.icon,
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(entry.label)) }
                            )
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.padding(padding)) {
                    when (tab) {
                        HomeTab.TODAY -> TodayTab(
                            plan = plan,
                            nowMillis = now,
                            log = log,
                            prices = prices,
                            onSmoke = { day -> viewModel.smokeOne(plan, day) }
                        )
                        HomeTab.PLAN -> PlanTab(plan = plan, nowMillis = now, log = log, prices = prices, onChangePlan = onChangePlan)
                        HomeTab.ACCOUNT -> AccountTab(
                            accountName = accountName,
                            onCreateAccount = {
                                authViewModel.switchMode(register = true)
                                authRegister = true
                            },
                            onSignIn = {
                                authViewModel.switchMode(register = false)
                                authRegister = false
                            },
                            onSignOut = viewModel::signOut
                        )
                    }
                }
            }
        }
    }
}
