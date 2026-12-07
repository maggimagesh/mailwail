package app.mailwail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mailwail.core.TestMail
import app.mailwail.data.Repository
import app.mailwail.data.TestStage
import app.mailwail.system.Step
import kotlinx.coroutines.delay

@Composable
fun MailTestScreen(repo: Repository, setup: SetupStatus, onBack: () -> Unit, onFixSetup: () -> Unit) {
    val test by repo.mailTest.collectAsState()
    val settings by repo.settings.collectAsState()
    val rules by repo.rules.collectAsState()
    val testSubject = TestMail.subjectFor(rules)
    val clipboard = LocalClipboardManager.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(test.stage) {
        while (test.stage == TestStage.WAITING) { delay(5_000L); now = System.currentTimeMillis() }
    }
    val waitedLong = test.stage == TestStage.WAITING && now - test.startedAt > 3 * 60_000L

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Real mail test", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }

        if (!setup.isDone(Step.LISTEN)) {
            Warning("Turn on \"Hear your Gmail\" first, or MailWail can't see the mail.", "Fix", onFixSetup)
        } else if (!settings.armed) {
            Warning("MailWail is paused, so it won't ring.", "Turn on") { repo.updateSettings { it.copy(armed = true) } }
        }

        when (test.stage) {
            TestStage.PASSED -> MwCard(container = MW.Sky) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MW.Navy, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("It works!", color = MW.Navy, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("MailWail rang at ${formatTime(test.passedAt)} for a real Gmail alert.", color = MW.Navy)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    YellowButton("Done", onClick = onBack)
                    OutlinedButton(onClick = { repo.resetMailTest() }, modifier = Modifier.height(52.dp)) { Text("Run again") }
                }
            }
            TestStage.WAITING -> MwCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Waiting for Gmail's alert…", fontWeight = FontWeight.SemiBold)
                        Text("Lock the phone. MailWail should ring within a minute of the mail arriving.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (test.sawUnmatched) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "A Gmail alert arrived, but its subject didn't fit your rules. Use the subject \"$testSubject\" exactly.",
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (waitedLong && test.alertsSeen == 0) {
                    Spacer(Modifier.height(8.dp))
                    Text("No Gmail alert has reached MailWail yet. Try the fixes below.", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = { repo.resetMailTest() }) { Text("Cancel test") }
            }
            TestStage.IDLE -> {
                MwCard {
                    StepLine(1, "Send yourself a mail with this subject:")
                    Row(
                        Modifier.fillMaxWidth().padding(start = 36.dp).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                            .padding(start = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(testSubject, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IconButton(onClick = { clipboard.setText(AnnotatedString(testSubject)) }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy subject")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    StepLine(2, "Tap the button below, then lock the phone.")
                    Spacer(Modifier.height(8.dp))
                    StepLine(3, "MailWail should ring within a minute of the mail arriving.")
                }
                YellowButton(
                    "I've sent it, start waiting",
                    onClick = { repo.startMailTest(System.currentTimeMillis()) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        MwCard(container = MW.Yellow.copy(alpha = 0.35f)) {
            Text("It didn't ring?", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Bullet("In Gmail, open Settings, tap your account, then Notifications, and choose All.")
            Bullet("Gmail sometimes stays quiet for mail you send to yourself. Send the test from another address.")
            Bullet("In the phone's Settings, check that Gmail's notifications are allowed.")
            Bullet("Check MailWail's switches are all on (Home shows a warning if one is off).")
        }
    }
}

@Composable
private fun StepLine(n: Int, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(28.dp).background(MW.Sky, CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", color = MW.Navy, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Text(text)
    }
}

@Composable
private fun Bullet(text: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text("•  ")
        Text(text)
    }
}

@Composable
private fun Warning(text: String, action: String, onAction: () -> Unit) {
    MwCard(container = MaterialTheme.colorScheme.errorContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(8.dp))
            Text(text, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}
