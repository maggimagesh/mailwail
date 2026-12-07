package app.mailwail.ui

import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mailwail.alarm.AlarmController
import app.mailwail.alarm.AlarmState
import app.mailwail.data.HistoryEntry
import app.mailwail.data.Outcome
import app.mailwail.data.Repository
import app.mailwail.listen.MailAlertListener
import app.mailwail.system.Step
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(repo: Repository, setup: SetupStatus, modifier: Modifier, onFixSetup: () -> Unit, onMailTest: () -> Unit) {
    val context = LocalContext.current
    val settings by repo.settings.collectAsState()
    val history by repo.history.collectAsState()
    val mailTest by repo.mailTest.collectAsState()
    val lastAlert by repo.lastMailAlertAt.collectAsState()
    val snoozedUntil by AlarmState.snoozedUntil.collectAsState()
    val ringing by AlarmState.ringing.collectAsState()

    Box(modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            Text("MailWail", fontFamily = MW.Bungee, fontSize = 32.sp, color = MaterialTheme.colorScheme.primary)
            Text("Loud alarms for the mails that matter", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (!setup.isDone(Step.LISTEN) || !setup.allDone) {
                val listenOff = !setup.isDone(Step.LISTEN)
                MwCard(container = MaterialTheme.colorScheme.errorContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (listenOff) "MailWail can't see your Gmail alerts yet" else "A phone switch is off, so the alarm may not ring",
                            color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onFixSetup) { Text("Fix") }
                    }
                }
            }

            ArmedCard(armed = settings.armed, onChange = { on -> repo.updateSettings { it.copy(armed = on) } })

            if (ringing != null || snoozedUntil > 0L) {
                MwCard(container = MW.Yellow) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (ringing != null) Icons.Rounded.NotificationsActive else Icons.Rounded.Snooze,
                            contentDescription = null, tint = MW.OnYellow)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (ringing != null) "Ringing now" else "Snoozed until ${formatTime(snoozedUntil)}",
                            color = MW.OnYellow, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { AlarmController.stop(context); AlarmState.clear() }) {
                            Text("Stop", color = MW.OnYellow, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            SectionTitle("Listening to")
            MwCard {
                val listening = setup.isDone(Step.LISTEN)
                val connected by MailAlertListener.connected.collectAsState()
                // Android connects the listener a moment after the app opens, so wait before warning.
                var settled by remember { mutableStateOf(false) }
                LaunchedEffect(listening) {
                    settled = false
                    delay(5_000)
                    settled = true
                }
                val cutOff = listening && !connected && settled
                LinkRow(
                    icon = Icons.Rounded.MarkEmailRead,
                    title = "Gmail alerts",
                    subtitle = when {
                        !listening -> "Off · tap to turn on"
                        cutOff -> "On, but the phone cut MailWail off · tap to reconnect"
                        else -> "On · works offline, no internet needed" + if (lastAlert > 0) "\nLast alert seen: ${formatWhen(lastAlert)}" else ""
                    },
                    subtitleColor = if (listening && !cutOff) null else MaterialTheme.colorScheme.error,
                    onClick = {
                        if (cutOff) {
                            MailAlertListener.reconnect(context)
                            Toast.makeText(context, "Reconnecting to Gmail alerts. If this stays, turn MailWail's notification access off and on.", Toast.LENGTH_LONG).show()
                        } else {
                            onFixSetup()
                        }
                    },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LinkRow(
                    icon = Icons.Rounded.Science,
                    title = "Real mail test",
                    subtitle = if (mailTest.passedAt > 0) "Passed ${formatWhen(mailTest.passedAt).replaceFirstChar { it.lowercase() }}" else "Not run yet · checks Gmail really wakes MailWail",
                    onClick = onMailTest,
                )
            }

            SectionTitle("Recent alarms · last 7 days")
            MwCard {
                if (history.isEmpty()) {
                    Text("No alarms yet. When a mail fits your rules, it shows here.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    history.take(5).forEachIndexed { i, h ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        HistoryRow(h)
                    }
                }
            }
            Footer()
            Spacer(Modifier.height(88.dp))
        }

        ExtendedFloatingActionButton(
            onClick = { AlarmController.ringTest(context) },
            // Named for screen readers: the emulator tests found no name on this button.
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).semantics { contentDescription = "Test alarm" },
            containerColor = MW.Yellow, contentColor = MW.OnYellow,
            icon = { Icon(Icons.Rounded.Alarm, contentDescription = null) },
            text = { Text("Test alarm", fontWeight = FontWeight.SemiBold) },
        )
    }
}

@Composable
private fun ArmedCard(armed: Boolean, onChange: (Boolean) -> Unit) {
    val bg = if (armed) MW.Sky else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (armed) MW.Navy else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(28.dp)).padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).background(Color.White.copy(alpha = 0.55f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (armed) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsPaused,
                contentDescription = null, tint = fg, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(if (armed) "Armed" else "Paused", color = fg, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(if (armed) "Rings when a mail fits your rules" else "No alarms will ring", color = fg, fontSize = 14.sp)
        }
        Switch(
            checked = armed, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MW.Navy, checkedThumbColor = Color.White,
            ),
        )
    }
}

@Composable
private fun HistoryRow(h: HistoryEntry) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(h.subject.ifBlank { h.ruleName }, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val what = when (h.outcome) {
            Outcome.RINGING -> "Ringing"
            Outcome.STOPPED -> "Stopped"
            Outcome.SNOOZED -> "Snoozed"
            Outcome.MISSED -> "Rang, not stopped"
            Outcome.QUIET -> "Phone on silent, didn't ring"
            Outcome.REPLACED -> "A newer alarm took over"
        }
        Text(
            listOf(formatWhen(h.atMillis), if (h.isTest) "Test" else h.ruleName, what).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun YellowButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(26.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MW.Yellow, contentColor = MW.OnYellow),
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}
