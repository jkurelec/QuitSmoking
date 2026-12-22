package hr.senea.quitsmoking.ui.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.outlined.Flag
import hr.senea.quitsmoking.data.plan.PlanStats
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import hr.senea.quitsmoking.R
import hr.senea.quitsmoking.data.plan.QuitPlan
import hr.senea.quitsmoking.notify.Notifications
import kotlinx.coroutines.delay
import hr.senea.quitsmoking.ui.auth.AuthScreen
import hr.senea.quitsmoking.ui.auth.AuthViewModel

private enum class HomeTab(val label: Int, val selectedIcon: ImageVector, val icon: ImageVector) {
    TODAY(R.string.nav_today, Icons.Filled.Home, Icons.Outlined.Home),
    STATS(R.string.nav_stats, Icons.Filled.Insights, Icons.Outlined.Insights),
    PLAN(R.string.nav_plan, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    MORE(R.string.nav_more, Icons.Filled.AccountCircle, Icons.Outlined.AccountCircle)
}

// The app after setup: Today / Stats / Plan / More, switched with the bottom bar. A notification
// can ask for a tab (requestedTab: Notifications.TAB_*); it's consumed once shown.
@Composable
fun HomeScreen(
    plan: QuitPlan,
    onChangePlan: () -> Unit,
    requestedTab: String? = null,
    onTabRequestHandled: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.TODAY) }
    LaunchedEffect(requestedTab) {
        when (requestedTab) {
            Notifications.TAB_STATS -> tab = HomeTab.STATS
            Notifications.TAB_TODAY -> tab = HomeTab.TODAY
        }
        if (requestedTab != null) onTabRequestHandled()
    }
    // Sign-in / registration opened from the Account tab; covers the whole screen.
    var authRegister by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val authViewModel: AuthViewModel = hiltViewModel()

    val now by viewModel.now.collectAsState()
    val log by viewModel.log.collectAsState()
    val prices by viewModel.prices.collectAsState()
    val accountName by viewModel.accountName.collectAsState()
    val goal by viewModel.goal.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current
    val smokeFree = PlanStats.smokeFreeSinceMillis(plan, now) != null

    // Ask once (Android 13+) whether milestone notifications may be shown.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(settings.askedNotificationPermission) {
        if (Build.VERSION.SDK_INT >= 33 && !settings.askedNotificationPermission && !Notifications.canPost(context)) {
            // Settings start as defaults until read; only ask once they've loaded.
            delay(1_500)
            if (!viewModel.settings.value.askedNotificationPermission) {
                viewModel.markNotificationPermissionAsked()
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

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
                            // Once smoke-free, the plan tab is the journey so far.
                            val journey = entry == HomeTab.PLAN && smokeFree
                            NavigationBarItem(
                                selected = selected,
                                onClick = { tab = entry },
                                icon = {
                                    Icon(
                                        imageVector = when {
                                            journey && selected -> Icons.Filled.Flag
                                            journey -> Icons.Outlined.Flag
                                            selected -> entry.selectedIcon
                                            else -> entry.icon
                                        },
                                        contentDescription = null
                                    )
                                },
                                label = { Text(stringResource(if (journey) R.string.nav_journey else entry.label)) }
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
                            goal = goal,
                            settings = settings,
                            actions = TodayActions(
                                onSmoke = { day, trigger -> viewModel.smokeOne(plan, day, trigger) },
                                onResist = { trigger -> viewModel.resistCraving(plan, trigger) },
                                onStartWait = { trigger -> viewModel.startCravingWait(context, trigger) },
                                onEndWait = { passed -> viewModel.endCravingWait(context, plan, passed) },
                                onNrt = { type -> viewModel.useNrt(plan, type) },
                                onChangePrice = { price -> viewModel.changePrice(plan, price) },
                                onNewQuitDay = { viewModel.newQuitDay(plan) },
                                onCutDownAgain = onChangePlan,
                                onOpenStats = { tab = HomeTab.STATS },
                                goal = GoalActions(
                                    onSet = { viewModel.setGoal(it) },
                                    onRemove = { viewModel.removeGoal() },
                                    onComplete = { viewModel.completeGoal() }
                                )
                            )
                        )
                        HomeTab.STATS -> StatsTab(plan = plan, nowMillis = now, log = log, prices = prices, nrtEnabled = settings.nrtEnabled)
                        HomeTab.PLAN -> PlanTab(
                            plan = plan,
                            nowMillis = now,
                            log = log,
                            prices = prices,
                            paceSuggestionHiddenUntil = settings.paceSuggestionHiddenUntil,
                            onChangePace = { weeks -> viewModel.changePace(plan, weeks) },
                            onHidePaceSuggestion = { viewModel.hidePaceSuggestion(plan) },
                            onChangePlan = onChangePlan
                        )
                        HomeTab.MORE -> MoreTab(
                            accountName = accountName,
                            onCreateAccount = {
                                authViewModel.switchMode(register = true)
                                authRegister = true
                            },
                            onSignIn = {
                                authViewModel.switchMode(register = false)
                                authRegister = false
                            },
                            onSignOut = viewModel::signOut,
                            settings = settings,
                            onMilestoneNotifications = { viewModel.setMilestoneNotifications(it) },
                            onRecapNotifications = { viewModel.setRecapNotifications(it) },
                            onNrt = { viewModel.setNrtEnabled(it) },
                            onExport = { uri -> viewModel.exportTo(context, uri) },
                            onImport = { uri -> viewModel.importFrom(context, uri) },
                            backupMessage = viewModel.backupMessage,
                            onBackupMessageShown = viewModel::backupMessageShown
                        )
                    }
                }
            }
        }
    }
}
