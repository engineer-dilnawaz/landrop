package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.engineerdilnawaz.landrop.BuildConfig
import io.github.engineerdilnawaz.landrop.core.Node

/** This phone's name to others, and how pairing confirms. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(node: Node, go: Go, modifier: Modifier = Modifier) {
    val name = query(node, "") { node.selfName() }
    val mode = query(node, "type") { node.store.pairMode() }
    var editing by remember { mutableStateOf(false) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        LargeTopAppBar(
            title = { Text("Settings", fontWeight = FontWeight.SemiBold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.panel),
        )
        Row(Modifier.fillMaxWidth().clickable { editing = true }.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(name, node.store.identity.id, 56.dp)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(name, style = MaterialTheme.typography.titleLarge)
                Text("How other devices see this phone · Tap to change", style = MaterialTheme.typography.bodySmall, color = colors.muted)
            }
        }
        SectionLabel("Pairing confirms by", Modifier.padding(start = 20.dp, top = 24.dp, bottom = 4.dp))
        Choice("Typing a code", "The other device types the code this phone shows.", mode == "type") { node.store.setPairMode("type") }
        Choice("Comparing codes", "Both screens show a code; you both check they match.", mode == "compare") { node.store.setPairMode("compare") }
        SectionLabel("About", Modifier.padding(start = 20.dp, top = 24.dp, bottom = 4.dp))
        Text(
            "LANDrop ${BuildConfig.VERSION_NAME} · this phone's id ${node.store.identity.id.take(8)}",
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = colors.muted,
        )
        Spacer(Modifier.height(24.dp))
    }

    if (editing) {
        var draft by remember { mutableStateOf(name) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Name") },
            text = { OutlinedTextField(draft, { draft = it.take(60) }, singleLine = true) },
            confirmButton = { TextButton(enabled = draft.isNotBlank(), onClick = { node.rename(draft); editing = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Choice(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}
