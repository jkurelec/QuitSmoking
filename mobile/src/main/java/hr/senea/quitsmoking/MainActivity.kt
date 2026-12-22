package hr.senea.quitsmoking

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hr.senea.quitsmoking.notify.Notifications
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dagger.hilt.android.AndroidEntryPoint
import hr.senea.quitsmoking.ui.AppState
import hr.senea.quitsmoking.ui.AppViewModel
import hr.senea.quitsmoking.ui.home.HomeScreen
import hr.senea.quitsmoking.ui.setup.SetupScreen
import hr.senea.quitsmoking.ui.theme.QuitSmokingTheme
import hr.senea.quitsmoking.ui.welcome.WelcomeFlow

private enum class Screen { LOADING, WELCOME, SETUP, EDIT_PLAN, HOME }

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    // A tab asked for by a notification (Notifications.EXTRA_TAB), until Home has shown it.
    private var requestedTab by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requestedTab = intent.getStringExtra(Notifications.EXTRA_TAB)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) requestedTab = intent.getStringExtra(Notifications.EXTRA_TAB)
        enableEdgeToEdge()
        setContent {
            QuitSmokingTheme {
                // Paints the warm theme background behind every screen and sets the default
                // content color, so screens without their own Scaffold match the rest.
                Surface(modifier = Modifier.fillMaxSize()) {
                    val appViewModel: AppViewModel = hiltViewModel()
                    val state by appViewModel.state.collectAsState()

                    val current = state
                    val screen = when {
                        current is AppState.Loading -> Screen.LOADING
                        current is AppState.Welcome -> Screen.WELCOME
                        current is AppState.NeedsSetup -> Screen.SETUP
                        appViewModel.editingPlan -> Screen.EDIT_PLAN
                        else -> Screen.HOME
                    }

                    // Keyed on the screen only, so plan updates on Home don't re-run the fade.
                    Crossfade(targetState = screen, label = "appScreen") { target ->
                        when (target) {
                            // Reading the saved plan takes a moment; show the blank themed
                            // background rather than flashing setup first.
                            Screen.LOADING -> Box(modifier = Modifier.fillMaxSize())
                            Screen.WELCOME -> WelcomeFlow(onDone = appViewModel::finishWelcome)
                            Screen.SETUP -> SetupScreen(
                                viewModel = hiltViewModel(key = "setup-${appViewModel.setupSession}")
                            )
                            Screen.EDIT_PLAN -> SetupScreen(
                                viewModel = hiltViewModel(key = "setup-${appViewModel.setupSession}"),
                                existingPlan = (current as? AppState.Ready)?.plan,
                                onCancel = appViewModel::stopEditingPlan,
                                onSaved = appViewModel::stopEditingPlan
                            )
                            Screen.HOME -> (current as? AppState.Ready)?.let { ready ->
                                HomeScreen(
                                    plan = ready.plan,
                                    onChangePlan = appViewModel::startEditingPlan,
                                    requestedTab = requestedTab,
                                    onTabRequestHandled = { requestedTab = null }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
