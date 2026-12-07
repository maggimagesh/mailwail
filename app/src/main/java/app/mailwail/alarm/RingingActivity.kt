package app.mailwail.alarm

import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.mailwail.data.Repository
import app.mailwail.ui.MW
import app.mailwail.ui.MailWailTheme
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/** The full-screen alarm, shown over the lock screen. */
class RingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Back does nothing: the alarm is stopped only with Stop or Snooze.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        if (AlarmState.ringing.value == null) {
            finish()
            return
        }
        val snoozeMinutes = Repository.get(this).settings.value.snoozeMinutes
        setContent {
            MailWailTheme {
                val ringing by AlarmState.ringing.collectAsState()
                val r = ringing
                LaunchedEffect(r) { if (r == null) finish() }
                if (r != null) {
                    RingingScreen(
                        ringing = r,
                        snoozeMinutes = snoozeMinutes,
                        onStop = { AlarmController.stop(this); finish() },
                        onSnooze = { AlarmController.snooze(this); finish() },
                    )
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (event?.repeatCount == 0) {
                AlarmController.snooze(this)
                finish()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
private fun RingingScreen(ringing: Ringing, snoozeMinutes: Int, onStop: () -> Unit, onSnooze: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) { delay(1_000L); now = System.currentTimeMillis() }
    }
    val shake = rememberInfiniteTransition(label = "shake")
    val angle by shake.animateFloat(
        initialValue = -14f, targetValue = 14f,
        animationSpec = infiniteRepeatable(tween(110), RepeatMode.Reverse), label = "angle",
    )
    Column(
        modifier = Modifier.fillMaxSize().background(MW.Sky).systemBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(now)),
            color = MW.Navy, fontSize = 64.sp, fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(132.dp).background(MW.Yellow, CircleShape).border(6.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MW.Navy,
                modifier = Modifier.size(72.dp).rotate(angle))
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "${ringing.ruleName}!", fontFamily = MW.Bungee, color = MW.Navy, fontSize = 30.sp,
            textAlign = TextAlign.Center, lineHeight = 36.sp,
        )
        Spacer(Modifier.height(16.dp))
        Column(
            Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(20.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(Icons.Rounded.Mail, if (ringing.isTest) "Test alarm" else ringing.sender.ifBlank { "Gmail" })
            Text(ringing.subject.ifBlank { "A mail fits your rule" }, color = MW.Navy, fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth().height(72.dp),
            shape = RoundedCornerShape(36.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MW.Yellow, contentColor = MW.OnYellow),
        ) { Text("Stop", fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onSnooze,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            border = androidx.compose.foundation.BorderStroke(2.dp, MW.Navy),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MW.Navy),
        ) { Text("Snooze $snoozeMinutes min", fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(8.dp))
        Text("A volume button silences it too. It rings again until you tap Stop.", color = MW.Navy, fontSize = 13.sp)
    }
}

@Composable
private fun Row(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MW.SkyText, modifier = Modifier.size(18.dp))
        Spacer(Modifier.size(6.dp))
        Text(label, color = MW.SkyText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
