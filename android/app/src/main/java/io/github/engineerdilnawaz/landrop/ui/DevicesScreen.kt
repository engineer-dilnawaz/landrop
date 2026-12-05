package io.github.engineerdilnawaz.landrop.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.engineerdilnawaz.landrop.R
import io.github.engineerdilnawaz.landrop.core.Node
import io.github.engineerdilnawaz.landrop.core.PairView
import io.github.engineerdilnawaz.landrop.core.PeerError
import io.github.engineerdilnawaz.landrop.core.pairChatId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Devices: paired ones to chat with, and LANDrops nearby to pair with; another by its link when they can't see each other. */
@Composable
fun DevicesScreen(node: Node, incoming: List<PairView>, go: Go, modifier: Modifier) {
    val heard by node.discovery.heard.collectAsStateWithLifecycle()
    val paired = query(node, emptyList()) { node.store.paired() }
    val pairedIds = paired.map { it.id }.toSet()
    val nearby = heard.values.filter { it.id !in pairedIds }.sortedBy { it.name.lowercase() }
    // Here first, then the most recently seen.
    val onLanDrop = paired.sortedWith(compareByDescending<io.github.engineerdilnawaz.landrop.core.PairedDevice> { heard.containsKey(it.id) }.thenByDescending { it.lastSeen ?: 0 })
    var error by remember { mutableStateOf<String?>(null) }
    var joining by remember { mutableStateOf(false) }
    var open by rememberSaveable { mutableStateOf(true) }

    fun pair(deviceId: String) {
        error = null
        node.scope.launch {
            try {
                node.pairing.start(deviceId)
            } catch (e: PeerError) {
                error = e.message
            }
        }
    }

    Column(modifier.fillMaxSize().background(colors.panel)) {
        HomeHeader(node, go)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BarSpace)) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).clip(Squircle(20.dp)).clickable { joining = true }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconTile(Icons.Outlined.Link, background = colors.chipOn, tint = colors.chipOnInk, size = 49)
                    Spacer(Modifier.width(14.dp))
                    TwoLines("Join with a link", "Another LANDrop, from its link or address", Modifier.weight(1f))
                }
            }
            items(incoming, key = { it.requestId }) { IncomingCard(node, it) }

            if (onLanDrop.isNotEmpty()) {
                item { Section("On LANDrop", onLanDrop.size, open) { open = !open } }
                if (open) items(onLanDrop, key = { "p" + it.id }) { d ->
                    val here = heard.containsKey(d.id)
                    DeviceRow(
                        d.name, d.face ?: d.id, here,
                        if (d.unpaired) "Unpaired" else lastSeen(here, d.lastSeen),
                        onClick = { go.chat(pairChatId(d.id)) },
                        action = if (d.unpaired && here) ({ ChipAction("Pair again") { pair(d.id) } }) else null,
                    )
                }
            }

            item { Section("Nearby", nearby.size.takeIf { it > 0 }) }
            error?.let { item { Text(it, Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = colors.danger, fontSize = 13.5.sp) } }
            if (nearby.isEmpty()) item { Looking() }
            items(nearby, key = { "n" + it.id }) { seen ->
                DeviceRow(seen.name, seen.face ?: seen.id, true, "On this Wi-Fi", action = { ChipAction("Pair") { pair(seen.id) } })
            }
        }
    }

    if (joining) JoinSheet(node) { joining = false }
}

@Composable
private fun DeviceRow(name: String, seed: String, online: Boolean, status: String, onClick: (() -> Unit)? = null, action: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).clip(Squircle(20.dp)).let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OnlineAvatar(name, seed, online)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontSize = 15.5.sp, fontWeight = FontWeight.Medium, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, fontSize = 13.5.sp, color = if (online && status == "online") colors.accent else colors.muted, maxLines = 1)
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            action()
        }
    }
}

/** An address that could be on this Wi-Fi: an IPv4 address or a host name, maybe with a port. */
private val addressPattern = Regex("^(https?://)?([a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)*)(:\\d{1,5})?/?$")

/** Join a LANDrop by its link or address, for a Wi-Fi where devices can't find each other by themselves. */
@Composable
private fun JoinSheet(node: Node, close: () -> Unit) {
    var address by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun join() {
        val typed = address.trim()
        if (!addressPattern.matches(typed)) {
            error = "That isn’t an address on this Wi-Fi. It looks like 192.168.0.42 or http://192.168.0.42:4545."
            return
        }
        busy = true
        error = null
        scope.launch {
            val ok = withContext(Dispatchers.IO) { node.addByAddress(typed) }
            busy = false
            if (ok) close()
            else error = "No LANDrop answered there. Check the address, that LANDrop is open on that device, and that both are on the same Wi-Fi."
        }
    }

    Sheet(onDismiss = close, title = "Join with a link", subtitle = "On the other device, open LANDrop’s QR code and copy the link under it, or read out the address.") {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).height(48.dp).clip(Squircle(16.dp)).background(colors.field).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("http://", color = colors.muted, fontSize = 15.sp)
            Box(Modifier.weight(1f)) {
                if (address.isEmpty()) Text("192.168.0.42:4545", color = colors.muted.copy(alpha = 0.6f), fontSize = 15.sp)
                BasicTextField(
                    address, { address = it.removePrefix("http://"); error = null },
                    singleLine = true, cursorBrush = SolidColor(colors.accent),
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.foreground, fontSize = 15.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { if (!busy) join() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        AnimatedVisibility(error != null) {
            Text(error.orEmpty(), Modifier.padding(horizontal = 24.dp, vertical = 4.dp), color = colors.danger, fontSize = 13.sp)
        }
        SheetButtons(if (busy) "Checking…" else "Join", enabled = address.isNotBlank() && !busy, onCancel = close) { join() }
    }
}

/** Looking for LANDrops: rings spread out of LANDrop's mark like a signal, gently, and still when animations are off. */
@Composable
private fun Looking() {
    val transition = rememberInfiniteTransition(label = "looking")
    val time by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart), label = "rings")
    val accent = colors.accent
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(Squircle(28.dp)).background(colors.bar).padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(180.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val inner = 36.dp.toPx()
                val outer = size.minDimension / 2 - 2.dp.toPx()
                for (i in 0 until 3) {
                    val p = (time + i / 3f) % 1f
                    drawCircle(accent.copy(alpha = 0.5f * (1f - p)), radius = inner + (outer - inner) * p, center = Offset(size.width / 2, size.height / 2), style = Stroke(2.dp.toPx()))
                }
            }
            Box(Modifier.size(72.dp).clip(CircleShape).background(colors.accentFill), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(120.dp), colorFilter = ColorFilter.tint(Color.White))
            }
        }
        Text("Looking for LANDrop nearby", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground)
        Spacer(Modifier.height(6.dp))
        Text("Open LANDrop on a laptop or phone on this Wi-Fi and it shows up here.", fontSize = 13.5.sp, color = colors.muted, textAlign = TextAlign.Center)
    }
}
