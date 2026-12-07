package app.mailwail.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.mailwail.data.Repository
import app.mailwail.listen.MailAlertListener
import app.mailwail.system.Setup
import app.mailwail.system.Step

enum class Screen { HOME, RULES, SETTINGS, ONBOARDING, MAIL_TEST, PRIVACY }

/** What the screens need to know about the phone's switches, refreshed on every return to the app. */
data class SetupStatus(val done: Map<Step, Boolean>) {
    val allDone get() = done.values.all { it }
    fun isDone(step: Step) = done[step] == true
}

fun readSetup(context: Context) = SetupStatus(Step.entries.associateWith { Setup.isDone(context, it) })

@Composable
fun MailWailRoot() {
    val context = LocalContext.current
    val repo = remember { Repository.get(context) }
    val settings by repo.settings.collectAsState()

    var resumes by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        resumes++
        repo.refreshAsync()
        // If the phone cut MailWail off from Gmail alerts, ask Android to connect it again.
        if (!MailAlertListener.connected.value && Setup.isDone(context, Step.LISTEN)) MailAlertListener.reconnect(context)
    }
    val setup = remember(resumes) { readSetup(context) }

    var screen by rememberSaveable {
        mutableStateOf(if (settings.onboardingDone) Screen.HOME else Screen.ONBOARDING)
    }
    var backTo by rememberSaveable { mutableStateOf(Screen.HOME) }
    fun go(to: Screen) {
        if (to == Screen.MAIL_TEST || to == Screen.PRIVACY || to == Screen.ONBOARDING) backTo = screen
        screen = to
    }

    // Notifications need a runtime permission on Android 13 and later.
    var askedNotify by rememberSaveable { mutableStateOf(false) }
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        askedNotify = true
        resumes++
        if (!granted) Setup.open(context, Step.NOTIFY)
    }
    val allow: (Step) -> Unit = { step ->
        if (step == Step.NOTIFY && Build.VERSION.SDK_INT >= 33 && !askedNotify &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Setup.open(context, step)
        }
    }

    BackHandler(enabled = screen != Screen.HOME && !(screen == Screen.ONBOARDING && !settings.onboardingDone)) {
        screen = when (screen) {
            Screen.MAIL_TEST, Screen.PRIVACY -> backTo
            Screen.ONBOARDING -> backTo
            else -> Screen.HOME
        }
    }

    when (screen) {
        Screen.ONBOARDING -> OnboardingScreen(
            setup = setup,
            repo = repo,
            onAllow = allow,
            onTest = { go(Screen.MAIL_TEST) },
            onFinish = {
                repo.updateSettings { it.copy(onboardingDone = true) }
                screen = Screen.HOME
            },
        )
        Screen.MAIL_TEST -> MailTestScreen(repo = repo, setup = setup, onBack = { screen = backTo }, onFixSetup = { go(Screen.ONBOARDING) })
        Screen.PRIVACY -> PrivacyScreen(onBack = { screen = backTo })
        else -> Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = screen == Screen.HOME, onClick = { screen = Screen.HOME },
                        icon = { Icon(Icons.Rounded.Home, contentDescription = null) }, label = { Text("Home") },
                    )
                    NavigationBarItem(
                        selected = screen == Screen.RULES, onClick = { screen = Screen.RULES },
                        icon = { Icon(Icons.Rounded.Tune, contentDescription = null) }, label = { Text("Rules") },
                    )
                    NavigationBarItem(
                        selected = screen == Screen.SETTINGS, onClick = { screen = Screen.SETTINGS },
                        icon = { Icon(Icons.Rounded.Settings, contentDescription = null) }, label = { Text("Settings") },
                    )
                }
            },
        ) { padding ->
            val m = Modifier.padding(padding)
            when (screen) {
                Screen.RULES -> RulesScreen(repo, m)
                Screen.SETTINGS -> SettingsScreen(repo, m, onMailTest = { go(Screen.MAIL_TEST) }, onPrivacy = { go(Screen.PRIVACY) })
                else -> HomeScreen(
                    repo, setup, m,
                    onFixSetup = { go(Screen.ONBOARDING) },
                    onMailTest = { go(Screen.MAIL_TEST) },
                )
            }
        }
    }
}
