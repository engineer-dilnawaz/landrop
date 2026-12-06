package io.github.engineerdilnawaz.landrop.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.engineerdilnawaz.landrop.core.PairedDevice

private const val MAX_GROUP_NAME = 40

/**
 * A new group, full screen, as the laptops' sheet: its name, then the devices to put in it (only they see what's
 * shared there). Who you've picked rides along the top, a tap to take one out; Create says how many. Groups aren't
 * stored or sent yet, so creating one only says so.
 */
@Composable
fun NewGroupScreen(devices: List<PairedDevice>, online: Set<String>, onFindDevices: () -> Unit, onDismiss: () -> Unit, onCreate: (String, List<PairedDevice>) -> Unit) {
    BackHandler(onBack = onDismiss)
    var name by rememberSaveable { mutableStateOf("") }
    var q by rememberSaveable { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    val sorted = remember(devices) { devices.sortedBy { it.name.lowercase() } }
    val shown = remember(sorted, q) { sorted.filter { q.isBlank() || it.name.contains(q.trim(), ignoreCase = true) } }
    val chosen = sorted.filter { it.id in picked }
    val ready = name.isNotBlank() && picked.isNotEmpty()
    fun toggle(id: String) { if (id in picked) picked.remove(id) else picked.add(id) }

    Column(Modifier.fillMaxSize().background(colors.panel).clickable(interactionSource = null, indication = null) {}.imePadding()) {
        Header("New group", subtitle = "Only the devices you pick see what’s shared in it.", back = onDismiss)

        // The group's face and name, on a card.
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).fillMaxWidth().clip(Squircle(24.dp)).background(colors.field).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(56.dp).clip(Squircle(18.dp)).background(colors.chipOn), contentAlignment = Alignment.Center) {
                val initial = name.trim().firstOrNull()?.uppercaseChar()
                if (initial != null) Text("$initial", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = colors.chipOnInk)
                else Icon(Ico.People, null, Modifier.size(28.dp), tint = colors.chipOnInk)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                SettingsField(name, { name = it.take(MAX_GROUP_NAME) }, "Group name", fill = colors.panel)
                Text(
                    "${name.length}/$MAX_GROUP_NAME", Modifier.fillMaxWidth().padding(top = 4.dp, end = 4.dp),
                    fontSize = 11.5.sp, color = colors.muted, textAlign = TextAlign.End,
                )
            }
        }

        // Who's in so far: faces that pop in as they're picked, each with a small cross to take it out.
        AnimatedVisibility(chosen.isNotEmpty(), enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                items(chosen, key = { it.id }) { d ->
                    Column(
                        Modifier.animateItem().width(68.dp).clip(Squircle(14.dp)).clickable { picked.remove(d.id) }.padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box {
                            Avatar(d.name, d.face ?: d.id, 48.dp, deviceId = d.id)
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-2).dp).size(20.dp).clip(CircleShape).background(colors.panel).padding(2.dp)
                                    .clip(CircleShape).background(colors.muted),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Ico.Close, "Take out ${d.name}", Modifier.size(11.dp), tint = colors.panel) }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(d.name, fontSize = 11.5.sp, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                    }
                }
            }
        }

        if (devices.isNotEmpty()) {
            SearchField(q, { q = it }, "Search devices", Modifier.padding(start = 16.dp, end = 16.dp, top = if (chosen.isEmpty()) 12.dp else 0.dp, bottom = 4.dp))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 4.dp)) {
            when {
                devices.isEmpty() -> item { EmptyState(EmptyKind.Devices, "No other devices yet", "Pair one with the QR code first, then make a group with it.", "Find devices", onFindDevices) }
                shown.isEmpty() -> item { EmptyState(EmptyKind.Search, "No one called “${q.trim()}”", "Try another name.") }
                else -> {
                    item {
                        Text(
                            "DEVICES · ${devices.size}", Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp, color = colors.muted,
                        )
                    }
                    items(shown, key = { it.id }) { d -> MemberRow(d, d.id in online, d.id in picked) { toggle(d.id) } }
                }
            }
        }

        // Create, with how many: filled once there's a name and someone in it.
        if (devices.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().background(colors.panel).padding(horizontal = 16.dp, vertical = 12.dp).navigationBarsPadding()) {
                FilledAction(
                    if (picked.isEmpty()) "Create group" else "Create with ${picked.size}",
                    Modifier.fillMaxWidth(), enabled = ready,
                ) { onCreate(name.trim(), chosen) }
            }
        }
    }
}

/** A device to pick: its face, name and when it was last here, and a round tick that fills when it's in. */
@Composable
private fun MemberRow(d: PairedDevice, online: Boolean, on: Boolean, onClick: () -> Unit) {
    val fill by animateColorAsState(if (on) colors.accentFill else colors.muted.copy(alpha = 0.25f), label = "pick")
    val tick by animateFloatAsState(if (on) 1f else 0f, label = "tick")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(d.name, d.face ?: d.id, 48.dp, deviceId = d.id)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(d.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (d.unpaired) "Unpaired" else lastSeen(online, d.lastSeen), fontSize = 13.5.sp, color = colors.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(26.dp).clip(CircleShape).background(fill), contentAlignment = Alignment.Center) {
            Icon(Ico.Tick, null, Modifier.size(16.dp).graphicsLayer { scaleX = tick; scaleY = tick; alpha = tick }, tint = Color.White)
        }
    }
}
