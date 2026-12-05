package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.engineerdilnawaz.landrop.R
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView
import io.github.engineerdilnawaz.landrop.core.PeerError
import io.github.engineerdilnawaz.landrop.core.pairChatId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * LANDrops on this Wi-Fi now, to pair with, and the paired ones, here or away. While none is around, LANDrop's mark
 * ripples like a signal: it keeps looking, and anything that appears joins the list at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(node: Node, incoming: List<PairView>, go: Go, modifier: Modifier) {
    val openChat = go::chat
    val heard by node.discovery.heard.collectAsStateWithLifecycle()
    val paired = query(node, emptyList()) { node.store.paired() }
    val pairedIds = paired.map { it.id }.toSet()
    val nearby = heard.values.filter { it.id !in pairedIds }.sortedBy { it.name.lowercase() }
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Column(modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text("Devices", fontWeight = FontWeight.SemiBold) },
            actions = {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More") }
                DropdownMenu(menu, onDismissRequest = { menu = false }, shadowElevation = 0.dp, tonalElevation = 0.dp, containerColor = colors.field) {
                    DropdownMenuItem(text = { Text("Add by address") }, onClick = { menu = false; addOpen = true })
                }
            },
            scrollBehavior = scroll,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.panel, scrolledContainerColor = colors.panel),
        )
        LazyColumn(Modifier.fillMaxSize()) {
            items(incoming, key = { it.requestId }) { IncomingCard(node, it) }
            item { SectionLabel("Nearby", Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp)) }
            if (nearby.isEmpty()) item { Looking() }
            items(nearby, key = { "n" + it.id }) { seen ->
                DeviceRow(seen.name, seen.face ?: seen.id, "On this Wi-Fi") {
                    FilledTonalButton(
                        onClick = {
                            error = null
                            node.scope.launch {
                                try {
                                    node.pairing.start(seen.id)
                                } catch (e: PeerError) {
                                    error = e.message
                                }
                            }
                        },
                        shape = RoundedCornerShape(20.dp),
                    ) { Text("Pair") }
                }
            }
            error?.let { item { Text(it, color = colors.danger, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) } }
            if (paired.isNotEmpty()) {
                item { SectionLabel("Paired", Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp)) }
                items(paired, key = { "p" + it.id }) { d ->
                    val here = heard.containsKey(d.id)
                    DeviceRow(d.name, d.face ?: d.id, if (d.unpaired) "Unpaired" else if (here) "Here" else "Away", here, onClick = { openChat(pairChatId(d.id)) })
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (addOpen) {
        var address by remember { mutableStateOf("") }
        var failed by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { addOpen = false },
            title = { Text("Add by address") },
            text = {
                Column {
                    Text("For a Wi-Fi where devices can't find each other by themselves. Type the address LANDrop shows on that device.", color = colors.muted)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(address, { address = it; failed = false }, placeholder = { Text("192.168.1.20:4545") }, singleLine = true, isError = failed)
                    if (failed) Text("No LANDrop answered there.", color = colors.danger, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = address.isNotBlank() && !busy, onClick = {
                    busy = true
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { node.addByAddress(address) }
                        busy = false
                        if (ok) addOpen = false else failed = true
                    }
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { addOpen = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DeviceRow(name: String, seed: String, status: String, here: Boolean = true, onClick: (() -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(name, seed, 48.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (here) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(colors.accent))
                    Spacer(Modifier.width(6.dp))
                }
                Text(status, style = MaterialTheme.typography.bodyMedium, color = colors.muted)
            }
        }
        action?.invoke()
    }
}

/** Looking for LANDrops: rings spread out of LANDrop's mark like a signal, gently, and still when animations are off. */
@Composable
private fun Looking() {
    val transition = rememberInfiniteTransition(label = "looking")
    val time by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "rings")
    val accent = colors.accent
    Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(200.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val inner = 40.dp.toPx()
                val outer = size.minDimension / 2 - 2.dp.toPx()
                for (i in 0 until 3) {
                    val p = (time + i / 3f) % 1f
                    drawCircle(accent.copy(alpha = 0.55f * (1f - p)), radius = inner + (outer - inner) * p, center = Offset(size.width / 2, size.height / 2), style = Stroke(2.dp.toPx()))
                }
            }
            Box(Modifier.size(80.dp).clip(CircleShape).background(colors.accentFill), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(132.dp), colorFilter = ColorFilter.tint(androidx.compose.ui.graphics.Color.White))
            }
        }
        Text("Looking for LANDrop nearby", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Open LANDrop on a laptop or phone on this Wi-Fi and it shows up here.",
            style = MaterialTheme.typography.bodyMedium, color = colors.muted, textAlign = TextAlign.Center,
        )
    }
}
