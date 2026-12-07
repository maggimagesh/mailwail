@file:OptIn(ExperimentalLayoutApi::class)

package app.mailwail.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mailwail.alarm.AlarmController
import app.mailwail.core.AlarmSound
import app.mailwail.core.SettingsPolicy
import app.mailwail.data.Repository

@Composable
fun SettingsScreen(repo: Repository, modifier: Modifier, onMailTest: () -> Unit, onPrivacy: () -> Unit) {
    val context = LocalContext.current
    val s by repo.settings.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text("Settings", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)

        SectionTitle("Sound")
        MwCard {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AlarmSound.entries.forEach { sound ->
                    FilterChip(
                        selected = s.sound == sound,
                        onClick = { repo.updateSettings { it.copy(sound = sound) } },
                        label = { Text(sound.label) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (s.ringOnSilent) "Plays at your phone's Alarm volume. MailWail never turns it up."
                else "Plays at your phone's Ring volume, and stays quiet on silent, vibrate and Do Not Disturb. " +
                    "MailWail never turns it up.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SectionTitle("How it rings")
        MwCard {
            SwitchRow(
                "Ring even on silent and Do Not Disturb",
                if (s.ringOnSilent) "On: rings like a clock alarm, at your Alarm volume" else "Off: follows your phone's sound settings",
                s.ringOnSilent,
            ) { v ->
                repo.updateSettings { it.copy(ringOnSilent = v) }
            }
            SwitchRow("Vibrate", null, s.vibrate) { v -> repo.updateSettings { it.copy(vibrate = v) } }
            SwitchRow("Start soft, get louder", "Full volume after ${SettingsPolicy.RAMP_SECONDS} seconds", s.startSoft) { v ->
                repo.updateSettings { it.copy(startSoft = v) }
            }
            SwitchRow("Flash the torch", null, s.torch) { v -> repo.updateSettings { it.copy(torch = v) } }
            SwitchRow(
                "Ring until I stop it",
                if (s.ringUntilStopped) "Keeps ringing for up to an hour" else "Stops by itself after ${SettingsPolicy.AUTO_STOP_MINUTES} minutes",
                s.ringUntilStopped,
            ) { v -> repo.updateSettings { it.copy(ringUntilStopped = v) } }
        }

        SectionTitle("Ring again after")
        MwCard {
            Text(
                "Press a volume button or Snooze to silence the alarm. It rings again after this long, " +
                    "until you tap Stop.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsPolicy.SNOOZE_MINUTES.forEach { m ->
                    FilterChip(
                        selected = s.snoozeMinutes == m,
                        onClick = { repo.updateSettings { it.copy(snoozeMinutes = m) } },
                        label = { Text("$m min") },
                    )
                }
            }
        }

        SectionTitle("Check and privacy")
        MwCard {
            LinkRow(Icons.Rounded.Science, "Real mail test", "Send yourself a mail and see it ring", onMailTest)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LinkRow(Icons.Rounded.Lock, "Privacy and security", "No internet · nothing leaves your phone", onPrivacy)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LinkRow(Icons.Rounded.DeleteSweep, "Clear alarm history", "MailWail keeps it for 7 days", { confirmClear = true })
        }

        YellowButton("Test alarm now", onClick = { AlarmController.ringTest(context) }, modifier = Modifier.fillMaxWidth())
        Footer()
        Spacer(Modifier.height(16.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear alarm history?") },
            text = { Text("This removes the list of past alarms from this phone.") },
            confirmButton = { TextButton(onClick = { repo.clearHistory(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}
