package app.mailwail.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.mailwail.system.Setup

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
            Text("Privacy and security", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.fillMaxWidth().background(MW.Sky, RoundedCornerShape(28.dp)).padding(20.dp)) {
            Text("Your mail stays on this phone", color = MW.Navy, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("MailWail has no internet access, no server and no account.", color = MW.Navy)
        }
        MwCard {
            Fact(Icons.Rounded.CloudOff, "No internet at all",
                "MailWail doesn't have Android's internet permission, so it cannot send anything anywhere.")
            Fact(Icons.Rounded.MarkEmailRead, "Reads only mail alerts",
                "It looks only at notifications from Gmail, and only at the words your rules need.")
            Fact(Icons.Rounded.VisibilityOff, "No tracking at all", "No ads, no analytics, no crash reports, no sign-in.")
            Fact(Icons.Rounded.Inventory2, "Keeps almost nothing",
                "Only your rules, your settings and a list of alarms from the last 7 days. Phone backups skip all of it.")
        }
        MwCard {
            Text("Check it yourself", fontWeight = FontWeight.Bold)
            Text("Open App info, then Permissions. Internet is not in the list, because MailWail never asks for it.")
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { Setup.openAppInfo(context) }) { Text("Open App info") }
        }
        Text(
            "The GitHub and LinkedIn icons at the bottom of Home and Settings open the maker's profiles in your browser. " +
                "MailWail sends nothing with them.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Fact(icon: ImageVector, title: String, text: String) {
    Row(Modifier.padding(vertical = 8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
