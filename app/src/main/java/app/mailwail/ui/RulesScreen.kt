@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package app.mailwail.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HighlightOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.mailwail.core.Field
import app.mailwail.core.MatchMode
import app.mailwail.core.Rule
import app.mailwail.core.RuleInput
import app.mailwail.core.RuleMatcher
import app.mailwail.data.Repository

@Composable
fun RulesScreen(repo: Repository, modifier: Modifier) {
    val rules by repo.rules.collectAsState()
    var toDelete by remember { mutableStateOf<Rule?>(null) }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Spacer(Modifier.height(12.dp))
                Text("Rules", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("MailWail rings when a Gmail alert fits a rule that is on.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (rules.isEmpty()) {
                item { MwCard { Text("No rules yet. Tap New rule to add one.") } }
            }
            items(rules, key = { it.id }) { rule ->
                RuleCard(rule, onChange = repo::saveRule, onDelete = { toDelete = rule })
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
        ExtendedFloatingActionButton(
            onClick = { repo.saveRule(Rule(id = 0, name = "New rule", words = emptyList())) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = MW.Yellow, contentColor = MW.OnYellow,
            icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
            text = { Text("New rule", fontWeight = FontWeight.SemiBold) },
        )
    }

    toDelete?.let { rule ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete \"${rule.name}\"?") },
            text = { Text("MailWail will stop ringing for mails that fit this rule.") },
            confirmButton = { TextButton(onClick = { repo.deleteRule(rule.id); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun RuleCard(rule: Rule, onChange: (Rule) -> Unit, onDelete: () -> Unit) {
    var newWord by remember(rule.id) { mutableStateOf("") }
    var trySubject by remember(rule.id) { mutableStateOf("Doomsday bookings open at Rakki for 17 Dec") }
    var renaming by remember(rule.id) { mutableStateOf(false) }

    MwCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(rule.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    when {
                        !rule.enabled -> "Off"
                        rule.words.isEmpty() -> "Add a word to turn it on"
                        rule.fields.isEmpty() -> "Choose where to look"
                        else -> "On"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { renaming = true }) { Icon(Icons.Rounded.Edit, contentDescription = "Rename rule") }
            IconButton(onClick = onDelete) { Icon(Icons.Rounded.Delete, contentDescription = "Delete rule") }
            Switch(checked = rule.enabled, onCheckedChange = { onChange(rule.copy(enabled = it)) })
        }

        Spacer(Modifier.height(12.dp))
        Text("Words", fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            rule.words.forEach { w ->
                InputChip(
                    selected = true,
                    onClick = { onChange(rule.copy(words = rule.words - w)) },
                    label = { Text(w) },
                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove $w", modifier = Modifier.size(18.dp)) },
                )
            }
        }
        val addWord = {
            val words = RuleInput.words(newWord, rule.words)
            if (words != rule.words) onChange(rule.copy(words = words))
            newWord = ""
        }
        OutlinedTextField(
            value = newWord,
            onValueChange = { if (it.length <= 80) newWord = it },
            label = { Text("Add a word") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addWord() }),
            trailingIcon = {
                IconButton(onClick = addWord, enabled = newWord.isNotBlank()) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add word")
                }
            },
        )
        Text("\"booking\" also finds \"bookings\". Capitals don't matter.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Spacer(Modifier.height(12.dp))
        Text("Ring when the mail has", fontWeight = FontWeight.Medium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = rule.mode == MatchMode.ALL,
                onClick = { onChange(rule.copy(mode = MatchMode.ALL)) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text("All words") }
            SegmentedButton(
                selected = rule.mode == MatchMode.ANY,
                onClick = { onChange(rule.copy(mode = MatchMode.ANY)) },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text("Any word") }
        }

        Spacer(Modifier.height(12.dp))
        Text("Look in", fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Field.SUBJECT to "Subject", Field.PREVIEW to "Mail preview", Field.SENDER to "Sender").forEach { (f, label) ->
                FilterChip(
                    selected = f in rule.fields,
                    onClick = { onChange(rule.copy(fields = if (f in rule.fields) rule.fields - f else rule.fields + f)) },
                    label = { Text(label) },
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = trySubject,
            onValueChange = { if (it.length <= 300) trySubject = it },
            label = { Text("Try a subject line") },
            modifier = Modifier.fillMaxWidth(),
        )
        val hit = trySubject.isNotBlank() && RuleMatcher.matchesSubject(rule, trySubject)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (hit) Icons.Rounded.CheckCircle else Icons.Rounded.HighlightOff, contentDescription = null,
                tint = if (hit) MW.Good else MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(if (hit) "This subject would ring the alarm" else "This subject would not ring")
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(rule.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rule name") },
            text = {
                OutlinedTextField(value = name, onValueChange = { if (it.length <= 40) name = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = { onChange(rule.copy(name = RuleInput.name(name))); renaming = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
}
