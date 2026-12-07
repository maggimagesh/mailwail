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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mailwail.data.Repository
import app.mailwail.system.Setup
import app.mailwail.system.Step

private data class SetupItem(val step: Step?, val icon: ImageVector, val title: String, val why: String)

private val items = listOf(
    SetupItem(Step.NOTIFY, Icons.Rounded.Notifications, "Allow notifications", "So the alarm can show its Stop button."),
    SetupItem(Step.LISTEN, Icons.Rounded.MarkEmailRead, "Hear your Gmail",
        "MailWail reads Gmail's alerts on this phone. Nothing is sent anywhere."),
    SetupItem(Step.FULL_SCREEN, Icons.Rounded.Smartphone, "Wake the lock screen", "So the alarm fills the screen, even when locked."),
    SetupItem(Step.EXACT, Icons.Rounded.Alarm, "Ring again on snooze", "So a snoozed alarm rings on time."),
    SetupItem(Step.BATTERY, Icons.Rounded.BatteryChargingFull, "Never sleep at night",
        "Battery saving can stop a midnight alarm. Tap Allow and choose Allow or Unrestricted."),
    SetupItem(null, Icons.Rounded.Science, "Try it with a real mail", "Send yourself a test mail and hear MailWail ring."),
)

@Composable
fun OnboardingScreen(setup: SetupStatus, repo: Repository, onAllow: (Step) -> Unit, onTest: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    val mailTest by repo.mailTest.collectAsState()
    val doneCount = items.count { it.step?.let(setup::isDone) ?: (mailTest.passedAt > 0) }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("MailWail", fontFamily = MW.Bungee, fontSize = 28.sp, color = MaterialTheme.colorScheme.primary)
        Text("Let's make it loud", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Five quick switches and one test. Each Allow opens a phone setting; switch it on and come back.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        LinearProgressIndicator(progress = { doneCount / items.size.toFloat() }, modifier = Modifier.fillMaxWidth())
        Text("$doneCount of ${items.size} done", style = MaterialTheme.typography.bodySmall)

        items.forEach { item ->
            val done = item.step?.let(setup::isDone) ?: (mailTest.passedAt > 0)
            MwCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).background(if (done) MW.Sky else MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (done) Icons.Rounded.Check else item.icon, contentDescription = null,
                            tint = if (done) MW.Navy else MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, fontWeight = FontWeight.SemiBold)
                        Text(item.why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.width(8.dp))
                    when {
                        item.step == null -> OutlinedButton(onClick = onTest) { Text(if (done) "Again" else "Try") }
                        done -> Text("Done", color = MW.Good, fontWeight = FontWeight.SemiBold)
                        else -> Button(onClick = { onAllow(item.step) }) { Text("Allow") }
                    }
                }
                if (item.step == Step.LISTEN && !done) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "If Android says \"Restricted setting\": open App info, tap ⋮ at the top right, choose " +
                            "\"Allow restricted settings\", then come back and tap Allow again.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { Setup.openAppInfo(context) }) { Text("Open App info") }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        YellowButton(
            if (setup.allDone) "Done, take me home" else "Finish later",
            onClick = onFinish, modifier = Modifier.fillMaxWidth(),
        )
        if (!setup.allDone) {
            Text("MailWail may stay quiet until every switch is on.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
